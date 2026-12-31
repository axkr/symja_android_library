package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.ArrayList;
import java.util.Arrays;
import java.math.BigInteger;
import java.util.BitSet;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import org.logicng.datastructures.Assignment;
import org.logicng.datastructures.Substitution;
import org.logicng.datastructures.Tristate;
import org.logicng.formulas.CFalse;
import org.logicng.formulas.CTrue;
import org.logicng.formulas.Formula;
import org.logicng.formulas.FormulaFactory;
import org.logicng.formulas.FormulaFactoryConfig;
import org.logicng.formulas.FormulaFactoryConfig.FormulaMergeStrategy;
import org.logicng.formulas.FormulaTransformation;
import org.logicng.formulas.Literal;
import org.logicng.formulas.Variable;
import org.logicng.knowledgecompilation.bdds.BDD;
import org.logicng.solvers.MiniSat;
import org.logicng.solvers.SATSolver;
import org.logicng.transformations.cnf.BDDCNFTransformation;
import org.logicng.transformations.cnf.CNFFactorization;
import org.logicng.transformations.dnf.DNFFactorization;
import org.logicng.transformations.simplification.AdvancedSimplifier;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.MachineUnderflow;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeException;
import org.matheclipse.core.eval.exception.NoEvalException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractArg1;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.IObjectArithmetic;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.util.AbstractAssumptions;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.eval.util.SolveUtils;
import org.matheclipse.core.expression.CenteredIntervalSym;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.IntervalDataSym;
import org.matheclipse.core.expression.IntervalSym;
import org.matheclipse.core.expression.RealNumberComparison;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.BDDExpr;
import org.matheclipse.core.expression.data.BDDParser;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBooleanFormula;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComparatorFunction;
import org.matheclipse.core.interfaces.IDataExpr;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IExpr.COMPARE_TERNARY;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPredicate;
import org.matheclipse.core.interfaces.IReal;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.parser.trie.TrieNode;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ITernaryComparator;
import org.matheclipse.external.fastutil.objects.Object2IntArrayMap;
import org.matheclipse.external.fastutil.objects.Object2IntMap;
import org.matheclipse.parser.client.math.MathException;

public final class BooleanFunctions {

  /**
   * <code>And(a, b)[x]</code> and the like reach the evaluator of their top head, but they are no
   * conjunction of <code>x</code>: such a call stays as it is.
   */
  private static boolean isCurriedCall(final IAST ast) {
    return !ast.head().isSymbol();
  }

  private static final int[] FULL_BITSETS = new int[] { //
      0b1, //
      0b11, //
      0b111, //
      0b1111, //
      0b11111, //
      0b111111, //
      0b1111111, //
      0b11111111, //
      0b111111111, //
      0b1111111111, //
      0b11111111111, //
      0b111111111111, //
      0b1111111111111, //
      0b11111111111111, //
      0b111111111111111 //
  };

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {

      CompareUtil.CONST_EQUAL = new Equal();
      CompareUtil.CONST_GREATER = new Greater();
      CompareUtil.CONST_LESS = new Less();
      CompareUtil.CONST_GREATER_EQUAL = new GreaterEqual();
      CompareUtil.CONST_LESS_EQUAL = new LessEqual();

      S.AllTrue.setEvaluator(new AllTrue());
      S.And.setEvaluator(new And());
      S.AnyTrue.setEvaluator(new AnyTrue());
      S.Between.setEvaluator(new Between());
      S.Boole.setEvaluator(new Boole());
      S.BooleanConvert.setEvaluator(new BooleanConvert());
      S.BooleanFunction.setEvaluator(new BooleanFunction());
      S.BooleanCountingFunction.setEvaluator(new BooleanCountingFunction());
      S.BooleanMaxterms.setEvaluator(new BooleanMaxterms());
      S.BooleanMinimize.setEvaluator(new BooleanMinimize());
      S.BooleanMinterms.setEvaluator(new BooleanMinterms());
      S.BooleanTable.setEvaluator(new BooleanTable());
      S.BooleanVariables.setEvaluator(new BooleanVariables());
      S.Equal.setEvaluator(CompareUtil.CONST_EQUAL);
      S.EqualTo.setEvaluator(new CompareOperator(S.EqualTo, S.Equal));
      S.Equivalent.setEvaluator(new Equivalent());
      S.Exists.setEvaluator(new Exists());
      S.ForAll.setEvaluator(new ForAll());
      S.Greater.setEvaluator(CompareUtil.CONST_GREATER);
      S.GreaterEqual.setEvaluator(new GreaterEqual());
      S.GreaterEqualThan.setEvaluator(new CompareOperator(S.GreaterEqualThan, S.GreaterEqual));
      S.GreaterThan.setEvaluator(new CompareOperator(S.GreaterThan, S.Greater));
      S.Implies.setEvaluator(new Implies());
      S.Inequality.setEvaluator(new Inequality());
      S.Less.setEvaluator(CompareUtil.CONST_LESS);
      S.LessEqual.setEvaluator(new LessEqual());
      S.LessEqualThan.setEvaluator(new CompareOperator(S.LessEqualThan, S.LessEqual));
      S.LessThan.setEvaluator(new CompareOperator(S.LessThan, S.Less));
      S.Max.setEvaluator(new Max());
      S.Min.setEvaluator(new Min());
      S.MinMax.setEvaluator(new MinMax());
      S.Nand.setEvaluator(new Nand());
      S.Negative.setEvaluator(new Negative());
      S.NoneTrue.setEvaluator(new NoneTrue());
      S.NonNegative.setEvaluator(new NonNegative());
      S.NonPositive.setEvaluator(new NonPositive());
      S.Majority.setEvaluator(new Majority());
      S.Nor.setEvaluator(new Nor());
      S.Not.setEvaluator(new Not());
      S.Or.setEvaluator(new Or());
      S.Positive.setEvaluator(new Positive());
      S.SameQ.setEvaluator(new SameQ());
      S.SatisfiabilityCount.setEvaluator(new SatisfiabilityCount());
      S.SatisfiabilityInstances.setEvaluator(new SatisfiabilityInstances());
      S.SatisfiableQ.setEvaluator(new SatisfiableQ());
      S.TautologyQ.setEvaluator(new TautologyQ());
      S.TrueQ.setEvaluator(new TrueQ());
      S.Unequal.setEvaluator(new Unequal());
      S.UnequalTo.setEvaluator(new CompareOperator(S.UnequalTo, S.Unequal));
      S.UnsameQ.setEvaluator(new UnsameQ());
      S.Xnor.setEvaluator(new Xnor());
      S.Xor.setEvaluator(new Xor());

    }
  }

  public static final class LogicFormula {

    /**
     * Create a map which assigns the position of each variable name in the given <code>vars</code>
     * array to the corresponding variable name.
     */
    public static Object2IntMap<String> name2Position(Variable[] vars) {
      Object2IntMap<String> map = new Object2IntArrayMap<String>();
      map.defaultReturnValue(-1);
      for (int i = 0; i < vars.length; i++) {
        map.put(vars[i].name(), i);
      }
      return map;
    }

    public static Object2IntMap<String> name2Position(List<Variable> vars) {
      Object2IntMap<String> map = new Object2IntArrayMap<String>();
      map.defaultReturnValue(-1);
      for (int i = 0; i < vars.size(); i++) {
        map.put(vars.get(i).name(), i);
      }
      return map;
    }

    final FormulaFactory factory;

    Map<IExpr, Variable> symbol2variableMap = new HashMap<IExpr, Variable>();
    Map<Variable, IExpr> variable2symbolMap = new HashMap<Variable, IExpr>();

    public LogicFormula() {
      FormulaFactoryConfig build =
          FormulaFactoryConfig.builder().formulaMergeStrategy(FormulaMergeStrategy.IMPORT).build();
      this.factory = new FormulaFactory(build);
    }

    public LogicFormula(List<Variable> variables) {
      this();
      for (int i = 0; i < variables.size(); i++) {
        addVariableToMap(variables.get(i));
      }
    }

    public LogicFormula(Variable[] variables) {
      this();
      for (int i = 0; i < variables.length; i++) {
        addVariableToMap(variables[i]);
      }
    }

    public Variable[] ast2Variable(final IAST listOfSymbols) {
      Variable[] result = new Variable[listOfSymbols.argSize()];
      for (int i = 1; i < listOfSymbols.size(); i++) {
        final IExpr arg = listOfSymbols.get(i);
        if (arg.isSymbol()) {
          ISymbol symbol = (ISymbol) arg;
          if (symbol.isFalse() || symbol.isTrue()) {
            String str = Errors.getMessage("ivar", F.list(symbol), EvalEngine.get());
            throw new ArgumentTypeException(str);
          }
          Variable v = symbol2variableMap.get(symbol);
          if (v == null) {
            final Variable value = factory.variable(symbol.getSymbolName());
            symbol2variableMap.put(symbol, value);
            variable2symbolMap.put(value, symbol);
            result[i - 1] = value;
          } else {
            result[i - 1] = v;
          }
        } else if (arg.isAST() && !arg.head().isBuiltInSymbol()) {
          // an indexed variable like q(1), named like the atoms in expr2LogicNGFormula()
          Variable v = symbol2variableMap.get(arg);
          if (v == null) {
            v = factory.variable(arg.fullFormString());
            symbol2variableMap.put(arg, v);
            variable2symbolMap.put(v, arg);
          }
          result[i - 1] = v;
        } else {
          String str = Errors.getMessage("ivar", F.list(arg), EvalEngine.get());
          throw new ArgumentTypeException(str);
        }
      }
      return result;
    }

    /**
     * Convert the {@link Formula} back to a {@link IExpr}.
     */
    public IExpr booleanFunction2Expr(final Formula formula) {
      if (formula instanceof org.logicng.formulas.And) {
        org.logicng.formulas.And a = (org.logicng.formulas.And) formula;
        IExpr[] result = new IExpr[a.numberOfOperands()];
        int i = 0;
        for (Formula f : a) {
          result[i++] = booleanFunction2Expr(f);
        }
        Arrays.sort(result, Comparators.LEXICAL_COMPARATOR);
        return F.And(result);
      } else if (formula instanceof org.logicng.formulas.Or) {
        org.logicng.formulas.Or a = (org.logicng.formulas.Or) formula;
        IExpr[] result = new IExpr[a.numberOfOperands()];
        int i = 0;
        for (Formula f : a) {
          result[i++] = booleanFunction2Expr(f);
        }
        Arrays.sort(result, Comparators.LEXICAL_COMPARATOR);
        return F.Or(result);
      } else if (formula instanceof org.logicng.formulas.Not) {
        org.logicng.formulas.Not a = (org.logicng.formulas.Not) formula;
        return F.Not(booleanFunction2Expr(a.operand()));
      } else if (formula instanceof CFalse) {
        return S.False;
      } else if (formula instanceof CTrue) {
        return S.True;
      } else if (formula instanceof Literal) {
        Literal a = (Literal) formula;
        if (a.phase()) {
          return mapToSymbol(a.variable());
        }
        IExpr expr = mapToSymbol(a.variable());
        return F.Not(expr);
      }
      String str = Errors.getMessage("argillegal",
          F.list(F.stringx(formula.toString()), F.stringx("LogicFormula")), EvalEngine.get());
      throw new ArgumentTypeException(str);
    }

    /**
     * Convert a formula in conjunctive or disjunctive normal form back to an expression in the
     * given <code>form</code>. The clauses of the normal form are simplified first, see
     * {@link #simplifyClauses(List, EvalEngine)}.
     *
     * <p>
     * The forms <code>"CNF"</code> and <code>"DNF"</code> are the normal forms themselves. The
     * other forms are written with one connective and negated literals:
     * <code>"AND"</code> and <code>"NOR"</code> from the clauses of the conjunctive normal form,
     * <code>"OR"</code> and <code>"NAND"</code> from the terms of the disjunctive normal form.
     *
     * @param formula a conjunction of disjunctions of literals if <code>conjunctive</code> is
     *        <code>true</code>, otherwise a disjunction of conjunctions of literals
     * @param form one of the names in {@link #CONJUNCTIVE_FORMS} or {@link #DISJUNCTIVE_FORMS}
     * @param conjunctive whether the formula is in conjunctive normal form
     */
    public IExpr normalForm2Expr(final Formula formula, String form, boolean conjunctive,
        EvalEngine engine) {
      if (formula instanceof CTrue) {
        return S.True;
      }
      if (formula instanceof CFalse) {
        return S.False;
      }
      List<List<Literal>> clauses = normalFormClauses(formula, conjunctive);
      if (clauses == null) {
        return booleanFunction2Expr(formula);
      }
      final java.util.Comparator<Literal> literalOrder = (l1, l2) -> {
        int cp = mapToSymbol(l1.variable()).compareTo(mapToSymbol(l2.variable()));
        if (cp != 0 || l1.phase() == l2.phase()) {
          return cp;
        }
        // a disjunctive form lists the literal before its negation, a conjunctive form after it
        return l1.phase() == conjunctive ? 1 : -1;
      };
      final java.util.Comparator<List<Literal>> clauseOrder = (c1, c2) -> {
        final int size = Math.min(c1.size(), c2.size());
        for (int i = 0; i < size; i++) {
          int cp = literalOrder.compare(c1.get(i), c2.get(i));
          if (cp != 0) {
            return cp;
          }
        }
        return Integer.compare(c1.size(), c2.size());
      };
      for (List<Literal> clause : clauses) {
        clause.sort(literalOrder);
      }
      clauses.sort(clauseOrder);
      if (simplifyClauses(clauses, engine)) {
        // an empty clause: a conjunction with a false part, a disjunction with a true part
        return conjunctive ? S.False : S.True;
      }
      clauses.sort(clauseOrder);

      final IASTAppendable result;
      switch (form) {
        case "AND":
          result = F.ast(S.And, clauses.size());
          break;
        case "OR":
          result = F.ast(S.Or, clauses.size());
          break;
        case "NAND":
          result = F.ast(S.Nand, clauses.size());
          break;
        case "NOR":
          result = F.ast(S.Nor, clauses.size());
          break;
        default:
          result = F.ast(conjunctive ? S.And : S.Or, clauses.size());
          break;
      }
      final boolean normalForm = form.equals("CNF") || form.equals("DNF");
      // a normal form combines its literals with the dual connective; the other forms negate the
      // literals of a clause and combine them with their own connective, which negates the result
      // (Nand, Nor) or is negated (And, Or)
      final boolean negatedOuter = result.head() == S.Nand || result.head() == S.Nor;
      final ISymbol inner =
          normalForm ? (conjunctive ? S.Or : S.And) : (ISymbol) result.head();
      for (List<Literal> clause : clauses) {
        if (normalForm) {
          if (clause.size() == 1) {
            result.append(literal2Expr(clause.get(0), false, engine));
          } else {
            IASTAppendable part = F.ast(inner, clause.size());
            for (Literal literal : clause) {
              part.append(literal2Expr(literal, false, engine));
            }
            result.append(part);
          }
        } else if (clause.size() == 1) {
          result.append(literal2Expr(clause.get(0), negatedOuter, engine));
        } else {
          IASTAppendable part = F.ast(inner, clause.size());
          for (Literal literal : clause) {
            part.append(literal2Expr(literal, !negatedOuter, engine));
          }
          result.append(negatedOuter ? part : F.Not(part));
        }
      }
      if (result.argSize() == 1 && (!negatedOuter || clauses.get(0).size() == 1)) {
        // a single clause is the result itself; a single literal was negated for Nand and Nor
        return negatedOuter ? literal2Expr(clauses.get(0).get(0), false, engine) : result.arg1();
      }
      return result;
    }

    /**
     * The expression of a literal or, if <code>negate</code> is <code>true</code>, of its
     * negation. The negation of an expression which is no variable is evaluated, which turns a
     * negated comparison into its complement.
     */
    private IExpr literal2Expr(Literal literal, boolean negate, EvalEngine engine) {
      final IExpr expr = mapToSymbol(literal.variable());
      if (literal.phase() != negate) {
        return expr;
      }
      return expr.isSymbol() || expr.isSlot() ? F.Not(expr) : engine.evaluate(F.Not(expr));
    }

    /**
     * The clauses of a formula in conjunctive normal form, or the terms of a formula in
     * disjunctive normal form, as lists of literals.
     *
     * @return <code>null</code> if the formula isn't in the normal form
     */
    private static List<List<Literal>> normalFormClauses(final Formula formula,
        boolean conjunctive) {
      final List<List<Literal>> clauses = new ArrayList<List<Literal>>();
      final boolean isOuter = conjunctive ? formula instanceof org.logicng.formulas.And
          : formula instanceof org.logicng.formulas.Or;
      if (isOuter) {
        for (Formula operand : formula) {
          List<Literal> clause = normalFormClause(operand, conjunctive);
          if (clause == null) {
            return null;
          }
          clauses.add(clause);
        }
      } else {
        List<Literal> clause = normalFormClause(formula, conjunctive);
        if (clause == null) {
          return null;
        }
        clauses.add(clause);
      }
      return clauses;
    }

    private static List<Literal> normalFormClause(final Formula formula, boolean conjunctive) {
      final List<Literal> clause = new ArrayList<Literal>();
      if (formula instanceof Literal) {
        clause.add((Literal) formula);
        return clause;
      }
      final boolean isInner = conjunctive ? formula instanceof org.logicng.formulas.Or
          : formula instanceof org.logicng.formulas.And;
      if (!isInner) {
        return null;
      }
      for (Formula operand : formula) {
        if (!(operand instanceof Literal)) {
          return null;
        }
        if (!clause.contains(operand)) {
          clause.add((Literal) operand);
        }
      }
      return clause;
    }

    /**
     * Simplify the clauses of a normal form with two rules, until neither applies any more:
     * <ul>
     * <li>a clause which contains all literals of another clause is removed;
     * <li>if a clause <code>A</code> has exactly one literal <code>x</code> which is not in a
     * clause <code>B</code>, and <code>B</code> contains the negation of <code>x</code>, the
     * negation is removed from <code>B</code>.
     * </ul>
     * In a disjunctive normal form these are <code>a || (a &amp;&amp; b) = a</code> and
     * <code>(a &amp;&amp; t) || (!a &amp;&amp; t &amp;&amp; s) = (a &amp;&amp; t) || (t &amp;&amp;
     * s)</code>, which merges two terms which differ in the sign of one literal; in a conjunctive
     * normal form the dual rules.
     *
     * @param clauses the clauses, which are changed
     * @return <code>true</code> if a clause lost all of its literals
     */
    private static boolean simplifyClauses(List<List<Literal>> clauses, EvalEngine engine) {
      boolean changed = true;
      while (changed) {
        changed = false;
        for (int i = 0; i < clauses.size(); i++) {
          engine.checkTimeLimit();
          for (int j = 0; j < clauses.size(); j++) {
            if (i == j) {
              continue;
            }
            final List<Literal> a = clauses.get(i);
            final List<Literal> b = clauses.get(j);
            if (a.size() > b.size()) {
              continue;
            }
            int missing = 0;
            Literal single = null;
            for (int k = 0; k < a.size() && missing < 2; k++) {
              if (!b.contains(a.get(k))) {
                missing++;
                single = a.get(k);
              }
            }
            if (missing == 0) {
              clauses.remove(j);
              if (j < i) {
                i--;
              }
              j--;
              changed = true;
            } else if (missing == 1 && b.remove(single.negate())) {
              if (b.isEmpty()) {
                return true;
              }
              changed = true;
            }
          }
        }
      }
      return false;
    }

    public IExpr factorSimplifyCNF(final Formula formula) {
      final AdvancedSimplifier simplifier = new AdvancedSimplifier();
      final Formula simplified = formula.transform(simplifier);
      return booleanFunction2Expr(new CNFFactorization().apply(simplified, false));
    }

    public IExpr factorSimplifyDNF(final Formula formula) {
      final AdvancedSimplifier simplifier = new AdvancedSimplifier();
      final Formula simplified = formula.transform(simplifier);
      return booleanFunction2Expr(new DNFFactorization().apply(simplified, false));
    }

    private IExpr mapToSymbol(Variable v) {
      IExpr s = variable2symbolMap.get(v);
      if (s != null) {
        return s;
      }
      s = F.Dummy(EvalEngine.uniqueName("LF$"));
      variable2symbolMap.put(v, s);
      return s;
    }

    private Formula convertEquivalent(IAST ast, boolean substituteExpressions) {
      Formula[] result1 = new Formula[ast.argSize()];
      Formula[] result2 = new Formula[ast.argSize()];
      for (int i = 1; i < ast.size(); i++) {
        result1[i - 1] = factory.not(expr2LogicNGFormula(ast.get(i), substituteExpressions));
        result2[i - 1] = factory.not(result1[i - 1]);
      }
      return factory.or(factory.and(result1), factory.and(result2));
    }

    public Formula expr2LogicNGFormula(final IExpr logicExpr, boolean substituteExpressions)
        throws ArgumentTypeException {
      if (logicExpr instanceof IAST) {
        final IAST ast = (IAST) logicExpr;
        if (ast.head() instanceof BDDExpr) {
          BDD bdd = ((BDDExpr) ast.head()).toData();
          List<Variable> variableOrder = bdd.getVariableOrder();

          Formula formula = factory.importFormula(bdd.toFormula());
          if (ast.size() > 1) {
            HashMap<Variable, Formula> map = new HashMap<Variable, Formula>();
            for (int i = 1; i < ast.size(); i++) {
              map.put(factory.variable(variableOrder.get(i - 1).name()),
                  expr2LogicNGFormula(ast.get(i), substituteExpressions));
            }
            return formula.substitute(new Substitution(map));
          }
          return formula;
        }
        int functionID = ast.headID();
        if (functionID > ID.UNKNOWN) {
          switch (functionID) {
            case ID.And:
              if (ast.isAnd()) {
                return convertAnd(ast, substituteExpressions);
              }
              break;
            case ID.Or:
              if (ast.isOr()) {
                return convertOr(ast, substituteExpressions);
              }
              break;
            case ID.Nand:
              if (ast.isSameHeadSizeGE(S.Nand, 3)) {
                final Formula[] result = new Formula[ast.argSize()];
                ast.forEach((x, i) -> {
                  result[i - 1] = factory.not(expr2LogicNGFormula(x, substituteExpressions));
                });
                return factory.or(result);
              }
              break;
            case ID.Majority:
              if (ast.isSameHeadSizeGE(S.Majority, 2)) {
                final Formula[] arguments = new Formula[ast.argSize()];
                ast.forEach((x, i) -> {
                  arguments[i - 1] = expr2LogicNGFormula(x, substituteExpressions);
                });
                return majorityFormula(arguments, factory, EvalEngine.get());
              }
              break;
            case ID.Nor:
              if (ast.isSameHeadSizeGE(S.Nor, 3)) {
                Formula[] result = new Formula[ast.argSize()];
                ast.forEach((x, i) -> {
                  result[i - 1] = factory.not(expr2LogicNGFormula(x, substituteExpressions));
                });
                return factory.and(result);
              }
              break;
            case ID.Equivalent:
              if (ast.isSameHeadSizeGE(S.Equivalent, 3)) {
                return convertEquivalent(ast, substituteExpressions);
              }
              break;
            case ID.Xor:
              if (ast.isSameHeadSizeGE(S.Xor, 3)) {
                IAST dnf = xorToDNF(ast);
                if (dnf.isOr()) {
                  return convertOr(dnf, substituteExpressions);
                }
                if (dnf.isAnd()) {
                  return convertAnd(dnf, substituteExpressions);
                }
                return expr2LogicNGFormula(dnf, substituteExpressions);
              }
              break;
            case ID.Xnor:
              if (ast.isSameHeadSizeGE(S.Xnor, 3)) {
                IAST dnf = xorToDNF(ast);
                if (dnf.isOr()) {
                  return factory.not(convertOr(dnf, substituteExpressions));
                }
                if (dnf.isAnd()) {
                  return factory.not(convertAnd(dnf, substituteExpressions));
                }
                return factory.not(expr2LogicNGFormula(dnf, substituteExpressions));
              }
              break;
            case ID.If:
              if (ast.isAST(S.If, 4)) {
                // If(c, t, f), as the decision trees BooleanConvert writes: (c && t) || (!c && f)
                final Formula condition = expr2LogicNGFormula(ast.arg1(), substituteExpressions);
                return factory.or(
                    factory.and(condition,
                        expr2LogicNGFormula(ast.arg2(), substituteExpressions)),
                    factory.and(factory.not(condition),
                        expr2LogicNGFormula(ast.arg3(), substituteExpressions)));
              }
              break;
            case ID.Implies:
              if (ast.isAST(S.Implies, 3)) {
                return factory.implication(expr2LogicNGFormula(ast.arg1(), substituteExpressions),
                    expr2LogicNGFormula(ast.arg2(), substituteExpressions));
              }
              break;
            case ID.Not:
              if (ast.isNot()) {
                IExpr expr = ast.arg1();
                return factory.not(expr2LogicNGFormula(expr, substituteExpressions));
              }
              break;
            case ID.NotElement:
              if (ast.isAST(S.NotElement, 3)) {
                return factory.not(
                    expr2LogicNGFormula(F.Element(ast.arg1(), ast.arg2()), substituteExpressions));
              }
              break;
            case ID.Slot:
              return addSymbolOrSlotToMap(ast);
          }
        }
      } else if (logicExpr instanceof ISymbol) {
        ISymbol symbol = (ISymbol) logicExpr;
        if (symbol.isFalse()) {
          return factory.falsum();
        }
        if (symbol.isTrue()) {
          return factory.verum();
        }
        if (!symbol.isVariable() || symbol.hasProtectedAttribute()) {
          String message = Errors.getMessage("ivar", F.list(symbol), EvalEngine.get());
          throw new ArgumentTypeException(message);
        }
        return addSymbolOrSlotToMap(symbol);
      } else if (logicExpr instanceof BDDExpr) {
        BDD bdd = ((BDDExpr) logicExpr).toData();
        return bdd.toFormula();
      }
      if (substituteExpressions) {
        Variable v = symbol2variableMap.get(logicExpr);
        if (v == null) {
          final Variable value = factory.variable(logicExpr.fullFormString());
          symbol2variableMap.put(logicExpr, value);
          variable2symbolMap.put(value, logicExpr);
          return value;
        }
        return v;
      }
      String str = Errors.getMessage("argillegal", F.list(logicExpr, F.stringx("LogicFormula")),
          EvalEngine.get());
      throw new ArgumentTypeException(str);
    }

    private IExpr addVariableToMap(Variable variable) {
      IExpr v = variable2symbolMap.get(variable);
      if (v == null) {
        v = variableToExpr(variable);
        symbol2variableMap.put(v, variable);
        variable2symbolMap.put(variable, v);
      }
      return v;
    }

    public static IExpr variableToExpr(Variable variable) {
      String name = variable.name();
      final IExpr v;
      if (name.length() > 0 && name.charAt(0) == '#') {
        int slotNumber = 1;
        if (name.length() > 1) {
          String slotString = name.substring(1);
          slotNumber = Integer.parseInt(slotString);
        }
        v = F.Slot(slotNumber);
      } else {
        v = F.symbol(name);
      }
      return v;
    }

    private Formula addSymbolOrSlotToMap(IExpr symbolOrSlot) {
      Variable v = symbol2variableMap.get(symbolOrSlot);
      if (v == null) {
        final Variable value = factory.variable(symbolOrSlot.toString());
        symbol2variableMap.put(symbolOrSlot, value);
        variable2symbolMap.put(value, symbolOrSlot);
        return value;
      }
      return v;
    }

    private Formula convertOr(final IAST ast, boolean substituteExpressions) {
      final Formula[] result = new Formula[ast.argSize()];
      ast.forEach((x, i) -> result[i - 1] = expr2LogicNGFormula(x, substituteExpressions));
      return factory.or(result);
    }

    private Formula convertAnd(final IAST ast, boolean substituteExpressions) {
      final Formula[] result = new Formula[ast.argSize()];
      ast.forEach((x, i) -> result[i - 1] = expr2LogicNGFormula(x, substituteExpressions));
      return factory.and(result);
    }

    public FormulaFactory getFactory() {
      return factory;
    }

    private Collection<Variable> list2LiteralCollection(final IAST list) {
      Collection<Variable> arr = new ArrayList<Variable>(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        final IExpr arg = list.get(i);
        if (!arg.isSymbol()) {
          String str = Errors.getMessage("argillegal", F.list(arg, list), EvalEngine.get());
          throw new ArgumentTypeException(str);
        }

        ISymbol symbol = (ISymbol) arg;

        Variable v = symbol2variableMap.get(symbol);
        if (v == null) {
          final Variable value = factory.variable(symbol.getSymbolName());
          symbol2variableMap.put(symbol, value);
          variable2symbolMap.put(value, symbol);
        }
        arr.add(v);
      }
      return arr;
    }

    private static IASTMutable nullList(int size) {
      IASTMutable list = F.astMutable(S.List, size);
      for (int i = 0; i < size; i++) {
        list.set(i + 1, S.Null);
      }
      return list;
    }

    public IAST literals2BooleanList(final SortedSet<Literal> literals, Object2IntMap<String> map) {
      IASTMutable list = nullList(map.size());
      for (Literal a : literals) {
        int val = map.getInt(a.name());
        if (val != -1) {
          if (a.phase()) {
            list.set(val + 1, S.True);
          } else {
            list.set(val + 1, S.False);
          }
        }
      }
      return list;
    }

    public IAST literals2VariableList(final SortedSet<Literal> literals,
        Object2IntMap<String> map) {
      IASTMutable list = nullList(map.size());

      for (Literal a : literals) {
        final int val = map.getInt(a.name());
        if (val != -1) {
          if (a.phase()) {
            list.set(val + 1, F.Rule(variable2symbolMap.get(a.variable()), S.True));
          } else {
            list.set(val + 1, F.Rule(variable2symbolMap.get(a.variable()), S.False));
          }
        }
      }
      return list;
    }
  }

  /**
   * The nested list of a sparse array, whose elements <code>AllTrue</code>, <code>AnyTrue</code>
   * and <code>NoneTrue</code> test; any other expression is returned unchanged.
   */
  private static IExpr normalSparse(IExpr expr) {
    return expr instanceof ISparseArray ? ((ISparseArray) expr).normal(false) : expr;
  }

  private static class AllTrue extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = normalSparse(ast.arg1());
      if (arg1.isASTOrAssociation()) {
        IAST list = (IAST) arg1;
        IExpr head = ast.arg2();
        return allTrue(list, head, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }

    public IExpr allTrue(IAST list, IExpr head, EvalEngine engine) {
      IASTAppendable logicalAnd = F.And();

      if (!list.forAllValues(x -> {
        IExpr temp = engine.evaluate(F.unaryAST1(head, x));
        if (temp.isTrue()) {
          return true;
        } else if (temp.isFalse()) {
          return false;
        }
        logicalAnd.append(temp);
        return true;
      })) {
        return S.False;
      }

      if (logicalAnd.size() > 1) {
        return logicalAnd;
      }
      return S.True;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * The value of a conjunction whose argument at <code>position</code> is <code>False</code>:
   * <code>Undefined</code> if a later argument is <code>Undefined</code>, otherwise
   * <code>False</code>.
   */
  private static IExpr falseOrUndefined(IAST conjunction, int position) {
    return conjunction.exists(x -> x.isUndefined(), position + 1) ? S.Undefined : S.False;
  }

  private static class And extends AbstractCoreFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      if (ast.isAST0()) {
        return S.True;
      }

      boolean evaled = false;
      int index = 1;
      IExpr temp = F.NIL;

      IAST flattenedAST = EvalAttributes.flattenDeep(ast);
      if (flattenedAST.isPresent()) {
        evaled = true;
      } else {
        flattenedAST = ast;
      }

      int start = -1;
      for (int i = 1; i < flattenedAST.size(); i++) {
        temp = flattenedAST.get(i);
        if (temp.isBuiltInSymbol()) {
          if (temp.isUndefined()) {
            return S.Undefined;
          }
          if (temp.isFalse()) {
            return falseOrUndefined(flattenedAST, i);
          } else if (temp.isTrue()) {
            continue;
          }
        }

        temp = engine.evaluateNIL(temp);
        if (temp.isPresent()) {
          if (temp.isFalse()) {
            return falseOrUndefined(flattenedAST, i);
          } else if (temp.isTrue()) {
            continue;
          }
          evaled = true;
        } else {
          temp = flattenedAST.get(i);
        }
        start = i;
        break;
      }
      if (start < 0) {
        return S.True;
      }
      if (start > 1) {
        // the leading arguments True are dropped
        evaled = true;
      }

      IASTAppendable result = flattenedAST.subList(start);
      // the first argument which is not True was evaluated above
      result.set(index++, temp);

      for (int i = start + 1; i < flattenedAST.size(); i++) {
        temp = flattenedAST.get(i);
        if (temp.isFalse()) {
          return falseOrUndefined(flattenedAST, i);
        } else if (temp.isTrue()) {
          result.remove(index);
          evaled = true;
          continue;
        }

        temp = engine.evaluateNIL(temp);
        if (temp.isPresent()) {
          if (temp.isFalse()) {
            return falseOrUndefined(flattenedAST, i);
          } else if (temp.isTrue()) {
            result.remove(index);
            evaled = true;
            continue;
          }
          result.set(index, temp);
          evaled = true;
        } else {
          temp = flattenedAST.get(i);
        }
        index++;
      }
      if (result.isAST1()) {
        return result.arg1();
      }
      if (evaled) {
        if (result.isAST0()) {
          return S.True;
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.ONEIDENTITY, Attribute.FLAT);
    }
  }

  /**
   * Evaluate <code>head(x)</code>: return <code>true</code> if the result is <code>True</code>,
   * otherwise append a result which isn't <code>False</code> to the <code>collector</code>.
   */
  private static boolean collectUnlessTrue(IExpr x, IExpr head, IASTAppendable collector,
      EvalEngine engine) {
    IExpr temp = engine.evaluate(F.unaryAST1(head, x));
    if (temp.isTrue()) {
      return true;
    } else if (!temp.isFalse()) {
      collector.append(temp);
    }
    return false;
  }

  private static class AnyTrue extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = normalSparse(ast.arg1());
      if (arg1.isAST()) {
        IAST list = (IAST) arg1;
        IExpr head = ast.arg2();
        return anyTrue(list, head, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }

    public IExpr anyTrue(IAST list, IExpr head, EvalEngine engine) {
      IASTAppendable logicalOr = F.Or();
      if (list.exists(x -> collectUnlessTrue(x, head, logicalOr, engine))) {
        return S.True;
      }
      return logicalOr.isAST0() ? S.False : logicalOr;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class Between extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (arg1.isAST(S.CenteredInterval, 3) || arg2.isAST(S.CenteredInterval, 3)) {
        // a real centered interval is the interval {c - r, c + r}
        IAST interval1 = CenteredIntervalSym.centeredToInterval(arg1, true, engine);
        IAST interval2 = CenteredIntervalSym.centeredToInterval(arg2, true, engine);
        if (interval1.isPresent() || interval2.isPresent()) {
          return F.binaryAST2(S.Between, interval1.orElse(arg1), interval2.orElse(arg2));
        }
        return F.NIL;
      }
      if (arg2.isListOfLists()) {
        if (arg2.argSize() > 0) {
          IAST listOfPairs = (IAST) arg2;
          if (listOfPairs.forAll(IExpr::isList2)) {
            return betweenPairs(arg1, listOfPairs);
          }
        }
      } else if (arg2.isList2()) {
        IExpr min = arg2.first();
        IExpr max = arg2.second();
        return F.LessEqual(min, arg1, max);
      } else if (arg2.isInterval()) {
        if (arg2.argSize() == 0) {
          return S.False;
        }
        IAST intervalOfPairs = (IAST) arg2;
        if (intervalOfPairs.forAll(IExpr::isList2)) {
          if (intervalOfPairs.argSize() == 1) {
            IExpr min = intervalOfPairs.first().first();
            IExpr max = intervalOfPairs.first().second();
            if (!min.isRealResult() || !max.isRealResult()) {
              // the bounds of a symbolic interval may come in either order
              return F.Or(F.And(F.LessEqual(min, arg1), F.LessEqual(arg1, max)),
                  F.And(F.LessEqual(max, arg1), F.LessEqual(arg1, min)));
            }
          }
          return betweenPairs(arg1, intervalOfPairs);
        }
      }
      if (arg2.isEmptyList()) {
        // no interval contains the value
        return S.False;
      }

      if (arg2.isList() || arg2.isInterval()) {
        return Errors.printMessage(S.Between, "pair", F.List(arg2), engine);
      }
      return F.NIL;
    }

    private static IExpr betweenPairs(IExpr x, IAST sequenceOfPairs) {
      if (sequenceOfPairs.argSize() == 1) {
        IAST pair = (IAST) sequenceOfPairs.arg1();
        IExpr min = pair.arg1();
        IExpr max = pair.arg2();
        return F.LessEqual(min, x, max);
      }
      IASTAppendable result = F.ast(S.Or, sequenceOfPairs.argSize());
      for (int i = 1; i < sequenceOfPairs.size(); i++) {
        IAST pair = (IAST) sequenceOfPairs.get(i);
        IExpr min = pair.arg1();
        IExpr max = pair.arg2();
        result.append(F.LessEqual(min, x, max));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class Boole extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isTrue()) {
        return F.C1;
      } else if (arg1.isFalse()) {
        return F.C0;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class BooleanConvert extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return booleanConvert(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /** Print that <code>ast</code> is no valid specification of a boolean function. */
  private static @AllowNIL IExpr printInvalidSpecification(IAST ast, EvalEngine engine) {
    // `1` is not a valid `2` specification.
    return Errors.printMessage(ast.topHead(), "bspec", F.List(ast, ast.topHead()), engine);
  }

  private static class BooleanFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.BooleanFunction && (ast.argSize() < 1 || ast.argSize() > 4)) {
        return Errors.printMessage(S.BooleanFunction, "argb",
            F.List(S.BooleanFunction, F.ZZ(ast.argSize()), F.C1, F.C4), engine);
      }
      if (ast.head() instanceof BDDExpr && ast.size() > 1) {
        BDDExpr bddExpr = (BDDExpr) ast.head();
        BDD bdd = bddExpr.toData();
        List<Variable> variableOrder = bdd.getVariableOrder();
        if (ast.argSize() != 0 && ast.argSize() != variableOrder.size()) {
          return Errors.printMessage(S.BooleanFunction, "argrx",
              F.List(bddExpr, F.ZZ(ast.argSize()), F.ZZ(variableOrder.size())), engine);
        }
        FormulaFactory factory = bdd.underlyingKernel().factory();
        List<Literal> literals = new ArrayList<Literal>(variableOrder.size());
        for (int i = 0; i < ast.argSize(); i++) {
          Variable variable = variableOrder.get(i);
          final String name = variable.name();
          IExpr expr = ast.get(i + 1);
          if (expr.isTrue()) {
            literals.add(factory.literal(name, true));
          } else if (expr.isFalse()) {
            literals.add(factory.literal(name, false));
          } else {
            return F.NIL;
          }
        }
        BDD restrictedBDD = bdd.restrict(literals);
        if (restrictedBDD.isContradiction()) {
          return S.False;
        }
        if (restrictedBDD.isTautology()) {
          return S.True;
        }
        return BDDExpr.newInstance(restrictedBDD, bddExpr.isPureBooleanFunction());

      }
      if (ast.head() == S.BooleanFunction && ast.argSize() > 2 && !ast.last().isList()) {
        // BooleanFunction(k, variables, form) and BooleanFunction(k, n, variables, form)
        if (!ast.last().isString()) {
          return F.NIL;
        }
        final IExpr formula = engine.evaluate(ast.removeFromEnd(ast.argSize()));
        if (formula.isAST(S.BooleanFunction)) {
          return F.NIL;
        }
        final IExpr converted = engine.evaluate(F.BooleanConvert(formula, ast.last()));
        return converted.isAST(S.BooleanConvert) ? F.NIL : converted;
      }
      if (ast.head() == S.BooleanFunction && ast.isAST3()) {
        // the number of variables is given twice
        return ast.arg3().argSize() == ast.arg2().toIntDefault() //
            ? F.binaryAST2(S.BooleanFunction, ast.arg1(), ast.arg3())
            : F.NIL;
      }
      if (ast.head() == S.BooleanFunction && (ast.isAST1() || ast.isAST2())) {
        IExpr arg1 = ast.arg1();
        if (ast.isAST2() && ast.arg2().isZero() && arg1.isInteger()) {
          // a constant: the table has a single value
          return F.Function(F.booleSymbol(((IInteger) arg1).isOdd()));
        }

        // --- Parse: BooleanFunction("BDD" -> {-3, 0, 1, -2, 1, 3, -1, 2, 1, -1}) ---
        if (arg1.isRule()) {
          IAST rule = (IAST) arg1;
          if (rule.arg1().isString() && rule.arg1().toString().equals("BDD")
              && rule.arg2().isList()) {
            BDDExpr bddExpr = null;
            IAST list = (IAST) rule.arg2();
            int[] intVector = list.toIntVector();
            if (intVector != null && intVector.length >= 1) {
              BDD bdd = BDDParser.parseBDD(intVector, new FormulaFactory());
              if (bdd != null) {
                bddExpr = BDDExpr.newInstance(bdd, true);
                if (ast.isAST2() && ast.arg2().isList()) {
                  IAST variableList = (IAST) ast.arg2();
                  return booleanConvert(variableList.apply(bddExpr), false,
                      variableList.apply(bddExpr), engine);
                }
                return bddExpr;
              }
            }
          }
          return F.NIL;
        }
        // ---------------------------------------------------------------------------

        boolean rules = arg1.isListOfRules(false) && arg1.argSize() > 0;
        if (arg1.isList() && !rules && arg1.argSize() <= 1 << MAX_RULE_VARIABLES) {
          IInteger values = truthTableIndex(arg1);
          if (values == null || ast.isAST2() && !(ast.arg2().isList()
              && ast.arg2().argSize() == Integer.numberOfTrailingZeros(arg1.argSize()))) {
            return printInvalidSpecification(ast, engine);
          }
          if (arg1.argSize() == 1) {
            // a function without arguments
            IExpr value = values.isZero() ? S.False : S.True;
            return ast.isAST2() ? value : F.Function(value);
          }
        }
        IInteger index = rules ? ruleListIndex((IAST) arg1) : truthTableIndex(arg1);
        if (rules && index == null) {
          return F.NIL;
        }
        if (index != null) {
          final int argSize = rules ? ((IAST) arg1).arg1().first().argSize()
              : Integer.numberOfTrailingZeros(arg1.argSize());
          FormulaFactory factory = new FormulaFactory();
          Variable[] variables = new Variable[argSize];
          for (int i = 0; i < argSize; i++) {
            variables[i] = factory.variable("#" + (i + 1));
          }
          BDDExpr bddResult =
              BDDExpr.newInstance(bdd(booleanFormula(engine, index, variables, factory), variables,
                  factory), true);
          if (ast.isAST2()) {
            if (ast.arg2().isList() && ast.arg2().argSize() == argSize) {
              IAST variableList = (IAST) ast.arg2();
              return booleanConvert(variableList.apply(bddResult), false,
                  variableList.apply(bddResult), engine);
            }
            return F.NIL;
          }
          return bddResult;
        }
        if (arg1.isInteger() && ast.isAST2()) {
          IExpr arg2 = ast.arg2();
          IInteger k = (IInteger) arg1;
          if (!k.isNegative()) {
            if (arg2.isList()) {
              IAST listOfVariables = (IAST) arg2;
              int n = ast.arg2().argSize();
              if (n > 0 && n <= 64) {
                Formula booleanOrFormula = null;
                Variable[] variables = new Variable[n];
                FormulaFactory factory = new FormulaFactory();
                for (int i = 1; i < listOfVariables.size(); i++) {
                  IExpr variable = listOfVariables.get(i);
                  variables[i - 1] = factory.variable(variable.toString());
                }
                booleanOrFormula = booleanFormula(engine, k, variables, factory);
                if (booleanOrFormula == null) {
                  return F.NIL;
                }
                LogicFormula lf = new LogicFormula(variables);
                return lf.factorSimplifyDNF(booleanOrFormula);
              }
            } else {
              int n = arg2.toMachineInt();
              if (n > 0 && n <= 64) {
                Formula booleanOrFormula = null;
                Variable[] variables = new Variable[n];
                FormulaFactory factory = new FormulaFactory();
                for (int i = 0; i < n; i++) {
                  variables[i] = factory.variable("#" + (i + 1));
                }
                booleanOrFormula = booleanFormula(engine, k, variables, factory);
                if (booleanOrFormula == null) {
                  return F.NIL;
                }
                return BDDExpr.newInstance(bdd(booleanOrFormula, variables, factory), true);
              }
            }
          }
        }
      }
      return F.NIL;
    }

    /**
     * The decision diagram of a function of the <code>variables</code>, in their order. A constant
     * function keeps its number of arguments: <code>BooleanFunction(0, 2)</code> is a function of
     * two arguments.
     */
    private static BDD bdd(Formula formula, Variable[] variables, FormulaFactory factory) {
      org.logicng.knowledgecompilation.bdds.jbuddy.BDDKernel kernel =
          new org.logicng.knowledgecompilation.bdds.jbuddy.BDDKernel(factory,
              java.util.Arrays.asList(variables), 1000, 1000);
      return org.logicng.knowledgecompilation.bdds.BDDFactory.build(formula, kernel);
    }

    /** The most variables of a function given by a list of rules or values. */
    private static final int MAX_RULE_VARIABLES = 12;

    /**
     * The index <code>k</code> of <code>BooleanFunction(k, n)</code> of the function with the
     * <code>2^n</code> values <code>{v1, v2, ...}</code>, each <code>True</code>,
     * <code>False</code>, <code>1</code> or <code>0</code>, in the order of
     * <code>BooleanTable</code>: the first value belongs to the arguments which are all
     * <code>True</code>.
     *
     * @return <code>null</code> if <code>values</code> is no such list
     */
    private static IInteger truthTableIndex(IExpr values) {
      final int size = values.isList() ? values.argSize() : 0;
      if (size < 1 || size > 1 << MAX_RULE_VARIABLES || Integer.bitCount(size) != 1) {
        return null;
      }
      BigInteger index = BigInteger.ZERO;
      for (int i = 1; i <= size; i++) {
        IExpr value = ((IAST) values).get(i);
        if (value.isTrue() || value.isOne()) {
          index = index.setBit(size - i);
        } else if (!value.isFalse() && !value.isZero()) {
          return null;
        }
      }
      return F.ZZ(index);
    }

    /**
     * The index <code>k</code> of <code>BooleanFunction(k, n)</code> of the function given by the
     * rules <code>{{b1, b2, ...} -&gt; v, ...}</code>. A value <code>bi</code> is
     * <code>True</code>, <code>False</code>, <code>1</code>, <code>0</code> or <code>_</code> for
     * either; the first rule which matches an input gives its value. The inputs no rule matches
     * are free: they get the values which make the decision diagram smallest, as the restrict
     * operator chooses them - <code>{{1, _} -&gt; 1}</code> is the constant <code>True</code>,
     * <code>{{1, 1} -&gt; 1, {0, 0} -&gt; 0}</code> the first variable.
     *
     * @return <code>null</code> if the rules don't specify a function
     */
    private static IInteger ruleListIndex(IAST rules) {
      final int n = rules.arg1().first().isList() ? rules.arg1().first().argSize() : -1;
      if (n < 1 || n > MAX_RULE_VARIABLES) {
        return null;
      }
      final int size = 1 << n;
      // bit j of an input is the (n - j)-th argument: the first argument is the most significant
      int[] ones = new int[rules.argSize()];
      int[] zeros = new int[rules.argSize()];
      boolean[] values = new boolean[rules.argSize()];
      for (int i = 0; i < rules.argSize(); i++) {
        IAST rule = (IAST) rules.get(i + 1);
        if (!rule.arg1().isList() || rule.arg1().argSize() != n) {
          return null;
        }
        IExpr value = rule.arg2();
        if (value.isTrue() || value.isOne()) {
          values[i] = true;
        } else if (!value.isFalse() && !value.isZero()) {
          return null;
        }
        IAST lhs = (IAST) rule.arg1();
        for (int j = 0; j < n; j++) {
          IExpr b = lhs.get(j + 1);
          int bit = 1 << (n - 1 - j);
          if (b.isTrue() || b.isOne()) {
            ones[i] |= bit;
          } else if (b.isFalse() || b.isZero()) {
            zeros[i] |= bit;
          } else if (!b.isBlank()) {
            return null;
          }
        }
      }
      boolean[] on = new boolean[size];
      boolean[] care = new boolean[size];
      for (int v = 0; v < size; v++) {
        for (int i = 0; i < ones.length; i++) {
          if ((v & ones[i]) == ones[i] && (v & zeros[i]) == 0) {
            care[v] = true;
            on[v] = values[i];
            break;
          }
        }
      }
      boolean[] table = restrict(on, care, 0, size);
      BigInteger index = BigInteger.ZERO;
      for (int v = 0; v < size; v++) {
        if (table[v]) {
          index = index.setBit(v);
        }
      }
      return F.ZZ(index);
    }

    /**
     * The values of the truth table <code>f[from, from + length)</code> chosen freely outside the
     * care set <code>c</code>, splitting on the variables in their order: a function which is
     * constant on the care set is that constant, and a variable which has no care value on one
     * side is dropped.
     */
    private static boolean[] restrict(boolean[] f, boolean[] c, int from, int length) {
      boolean anyOn = false;
      boolean anyOff = false;
      for (int v = from; v < from + length; v++) {
        if (c[v]) {
          if (f[v]) {
            anyOn = true;
          } else {
            anyOff = true;
          }
        }
      }
      boolean[] result = new boolean[length];
      if (!anyOn || !anyOff) {
        java.util.Arrays.fill(result, anyOn);
        return result;
      }
      final int half = length / 2;
      boolean careLow = false;
      boolean careHigh = false;
      for (int v = 0; v < half; v++) {
        careLow |= c[from + v];
        careHigh |= c[from + half + v];
      }
      boolean[] low = careLow ? restrict(f, c, from, half) : null;
      boolean[] high = careHigh ? restrict(f, c, from + half, half) : null;
      System.arraycopy(low != null ? low : high, 0, result, 0, half);
      System.arraycopy(high != null ? high : low, 0, result, half, half);
      return result;
    }

    private Formula booleanFormula(EvalEngine engine, IInteger k, Variable[] variables,
        FormulaFactory factory) {
      final int n = variables.length;
      BitSet bs = IntegerFunctions.integerToBitSet(k);
      List<Formula> orFormula = new ArrayList<Formula>();
      for (int i = bs.nextSetBit(0); i >= 0; i = bs.nextSetBit(i + 1)) {
        Formula[] andFormula = new Formula[n];
        int shiftCounter = i;
        for (int j = n - 1; j >= 0; j--) {
          if ((shiftCounter & 1) == 1) {
            andFormula[j] = variables[j];
          } else {
            andFormula[j] = factory.not(variables[j]);
          }
          shiftCounter >>>= 1;
        }
        orFormula.add(factory.and(andFormula));
      }
      return factory.or(orFormula);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class BooleanCountingFunction extends AbstractFunctionEvaluator {
    private static final int SPEC_AT_MOST = 0;
    private static final int SPEC_EXACT = 1;
    private static final int SPEC_MULTI = 2;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr spec = ast.arg1();
      IExpr arg2 = ast.arg2();

      IExpr formArg = null;
      if (ast.argSize() == 3) {
        IExpr arg3 = ast.arg3();
        if (!arg3.isString()) {
          return F.NIL;
        }
        formArg = arg3;
      }

      final boolean slotForm;
      final IAST variableList;
      final int n;
      if (arg2.isList()) {
        slotForm = false;
        variableList = (IAST) arg2;
        n = variableList.argSize();
      } else {
        slotForm = true;
        n = arg2.toMachineInt();
        IASTAppendable slots = F.ListAlloc(n > 0 ? n : 1);
        for (int i = 1; i <= n; i++) {
          slots.append(F.Slot(i));
        }
        variableList = slots;
      }
      if (n <= 0 || n > Config.MAX_BOOLEAN_COUNTING_FUNCTION_VARIABLES) {
        return F.NIL;
      }

      int kind;
      int kValue = -1;
      boolean[] allowedCount = null;
      if (spec.isInteger() && !spec.isNegative()) {
        kind = SPEC_AT_MOST;
        kValue = spec.toIntDefault();
        if (kValue < 0) {
          kValue = n;
        }
      } else if (spec.isList()) {
        IAST list = (IAST) spec;
        if (list.argSize() == 1 && list.arg1().isList()) {
          // {{k1, k2, ...}}: the count is one of the numbers
          IAST counts = (IAST) list.arg1();
          if (!counts.forAll(c -> c.isInteger())) {
            return F.NIL;
          }
          kind = SPEC_MULTI;
          allowedCount = new boolean[n + 1];
          for (IExpr c : counts) {
            final int count = c.toIntDefault();
            if (count >= 0 && count <= n) {
              allowedCount[count] = true;
            }
          }
        } else if (list.argSize() == 1) {
          kind = SPEC_EXACT;
          kValue = list.arg1().toMachineInt();
        } else if (list.argSize() == 2 || list.argSize() == 3) {
          kind = SPEC_MULTI;
          if (!list.forAll(c -> c.isInteger())
              || (list.argSize() == 3 && !list.arg3().isPositive())) {
            return F.NIL;
          }
          IExpr first = list.arg1();
          if (first.isNegative()) {
            // the first count of the progression which isn't negative
            first = list.argSize() == 3 ? F.ZZ(((IInteger) first).toBigNumerator()
                .mod(((IInteger) list.arg3()).toBigNumerator())) : F.C0;
          }
          int kmin = countUpTo(first, n + 1);
          // no count at all up to a negative number
          int kmax = countUpTo(list.arg2(), n);
          int step = list.argSize() == 3 ? countUpTo(list.arg3(), n + 1) : 1;
          allowedCount = new boolean[n + 1];
          for (int c = kmin; c <= kmax; c += step) {
            allowedCount[c] = true;
          }
        } else {
          return F.NIL;
        }
      } else {
        return F.NIL;
      }

      FormulaFactory factory = new FormulaFactory();
      Variable[] variables = new Variable[n];
      for (int i = 0; i < n; i++) {
        String name = slotForm ? ("#" + (i + 1)) : variableList.get(i + 1).toString();
        variables[i] = factory.variable(name);
      }

      final Formula formula;
      switch (kind) {
        case SPEC_EXACT:
          formula = exactlyFormula(kValue, variables, factory);
          break;
        case SPEC_AT_MOST:
          formula = atMostFormula(kValue, variables, factory);
          break;
        default:
          formula = countingFormula(allowedCount, variables, factory);
          break;
      }

      if (slotForm && formArg == null) {
        if (formula.variables().isEmpty()) {
          // a constant, for which the decision diagram has no variables left
          return F.Function(formula.isConstantFormula() && formula == factory.verum() //
              ? S.True
              : S.False);
        }
        return BDDExpr.newInstance(formula.bdd(), true);
      }

      LogicFormula lf = new LogicFormula(variables);
      IExpr result =
          (kind == SPEC_MULTI) ? lf.factorSimplifyDNF(formula) : lf.booleanFunction2Expr(formula);

      if (formArg == null) {
        return result;
      }
      IExpr converted = booleanConvert(F.BooleanConvert(result, formArg), engine);
      if (!converted.isPresent()) {
        return F.NIL;
      }
      return slotForm ? F.Function(converted) : converted;
    }

    /**
     * A number of true values, cut at <code>limit</code>: there are no more values than variables.
     *
     * @return <code>-1</code> if <code>count</code> is no non-negative integer
     */
    private static int countUpTo(IExpr count, int limit) {
      if (!count.isInteger() || count.isNegative()) {
        return -1;
      }
      final int value = count.toIntDefault();
      return F.isNotPresent(value) ? limit : Math.min(value, limit);
    }

    private static Formula exactlyFormula(int k, Variable[] variables, FormulaFactory factory) {
      final int n = variables.length;
      if (k < 0 || k > n) {
        return factory.falsum();
      }
      boolean[] selected = new boolean[n];
      List<Formula> orFormula = new ArrayList<Formula>();
      for (int[] subset : combinations(n, k)) {
        Arrays.fill(selected, false);
        for (int idx : subset) {
          selected[idx] = true;
        }
        Formula[] andFormula = new Formula[n];
        for (int j = 0; j < n; j++) {
          andFormula[j] = selected[j] ? variables[j] : factory.not(variables[j]);
        }
        orFormula.add(factory.and(andFormula));
      }
      return factory.or(orFormula);
    }

    private static Formula atMostFormula(int k, Variable[] variables, FormulaFactory factory) {
      final int n = variables.length;
      if (k < 0) {
        return factory.falsum();
      }
      if (k >= n) {
        return factory.verum();
      }
      final int m = n - k;
      List<Formula> orFormula = new ArrayList<Formula>();
      for (int[] subset : combinations(n, m)) {
        Formula[] andFormula = new Formula[m];
        for (int t = 0; t < m; t++) {
          andFormula[t] = factory.not(variables[subset[t]]);
        }
        orFormula.add(factory.and(andFormula));
      }
      return factory.or(orFormula);
    }

    private static Formula countingFormula(boolean[] allowedCount, Variable[] variables,
        FormulaFactory factory) {
      final int n = variables.length;
      List<Formula> orFormula = new ArrayList<Formula>();
      final long total = 1L << n;
      for (long state = 0; state < total; state++) {
        int count = Long.bitCount(state);
        if (count <= n && allowedCount[count]) {
          Formula[] andFormula = new Formula[n];
          long shiftCounter = state;
          for (int j = n - 1; j >= 0; j--) {
            andFormula[j] = ((shiftCounter & 1L) == 1L) ? variables[j] : factory.not(variables[j]);
            shiftCounter >>>= 1;
          }
          orFormula.add(factory.and(andFormula));
        }
      }
      return factory.or(orFormula);
    }

    private static List<int[]> combinations(int n, int k) {
      List<int[]> result = new ArrayList<int[]>();
      if (k < 0 || k > n) {
        return result;
      }
      int[] c = new int[k];
      for (int i = 0; i < k; i++) {
        c[i] = i;
      }
      while (true) {
        result.add(c.clone());
        int i = k - 1;
        while (i >= 0 && c[i] == n - k + i) {
          i--;
        }
        if (i < 0) {
          break;
        }
        c[i]++;
        for (int j = i + 1; j < k; j++) {
          c[j] = c[j - 1] + 1;
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
    }
  }


  private static class BooleanMinimize extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // the relations as solved relations, x==2 instead of 2*x==4
      return SolveUtils.tidyResult(minimize(ast, engine), ast.arg1());
    }

    @AllowNIL
    private IExpr minimize(final IAST ast, EvalEngine engine) {
      try {
        if (ast.isAST2() && ast.arg2().isString()
            && OPERATOR_FORMS.contains(ast.arg2().toString())) {
          // written from the minimal disjunctive or conjunctive normal form
          final IExpr minimal = engine.evaluate(ast.setAtCopy(2, F.stringx(
              CONJUNCTIVE_FORMS.contains(ast.arg2().toString()) ? "CNF" : "DNF")));
          return F.BooleanConvert(minimal, ast.arg2());
        }
        LogicFormula lf = new LogicFormula();
        Formula formula = lf.expr2LogicNGFormula(ast.arg1(), true);
        final AdvancedSimplifier simplifier = new AdvancedSimplifier();
        FormulaTransformation transformation = transformation(ast, engine);
        if (transformation == null) {
          return F.NIL;
        }

        // the minimal conjunctive form is the negation of the minimal disjunctive form of !formula
        final Formula simplified = transformation instanceof BDDCNFTransformation
            ? formula.negate().transform(simplifier).transform(new DNFFactorization()).negate().nnf()
            : formula.transform(simplifier).transform(transformation);
        IExpr result = lf.booleanFunction2Expr(simplified);
        return result;
      } catch (final ValidateException ve) {
        Errors.printMessage(ast.topHead(), ve, engine);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      return ast.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class BooleanMinterms extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return inForm(ast, minMaxtermsEval(ast, engine, true), "DNF");
    }

    /**
     * The result of a call <code>BooleanMinterms(spec, vars, form)</code> in the given form. No
     * conversion is needed for the <code>nativeForm</code> of the function.
     */
    protected static IExpr inForm(IAST ast, IExpr result, String nativeForm) {
      if (!ast.isAST3() || result.isNIL() || ast.arg3().isString(nativeForm)) {
        return result;
      }
      return F.BooleanConvert(result, ast.arg3());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    /**
     * Evaluates the boolean minterms or maxterms for valid signatures and simplifies the resulting
     * Disjunctive/Conjunctive Normal Form. Invalid specifications print a "bspec" message and
     * return F.NIL.
     *
     * @param ast the AST passed to the evaluation
     * @param engine the evaluation engine
     * @param isMinterm true if computing minterms, false for maxterms
     * @return the evaluated expression or F.NIL if evaluation is not possible
     */
    protected static @AllowNIL IExpr minMaxtermsEval(final IAST ast, EvalEngine engine, boolean isMinterm) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.argSize() > 1 ? ast.arg2() : null;

      IAST vars = null;
      int n = -1;
      boolean returnFunction = false;

      if (arg2 != null) {
        // Check if arg2 is the number of variables (n) or a list of variables ({a1, a2, ...})
        if (arg2.isInteger()) {
          n = arg2.toIntDefault();
          if (n < 0 || n > 62) {
            return F.NIL;
          }
          returnFunction = true;
          IASTAppendable varsAppendable = F.ListAlloc(n);
          for (int i = 1; i <= n; i++) {
            varsAppendable.append(F.Slot(i));
          }
          vars = varsAppendable;
        } else if (arg2.isList()) {
          vars = (IAST) arg2;
          n = vars.argSize();
          if (n > 62) {
            return F.NIL;
          }
        } else {
          return F.NIL;
        }
      } else {
        // Single argument signature: BooleanMinterms(matrix)
        if (arg1.isListOfLists() && arg1.size() > 1) {
          IAST firstRow = (IAST) ((IAST) arg1).arg1();
          n = firstRow.argSize();
          if (n > 62) {
            return F.NIL;
          }
          returnFunction = true;
          IASTAppendable varsAppendable = F.ListAlloc(n);
          for (int i = 1; i <= n; i++) {
            varsAppendable.append(F.Slot(i));
          }
          vars = varsAppendable;
        } else {
          return printInvalidSpecification(ast, engine);
        }
      }

      List<Long> kValues = new ArrayList<>();

      // Matrix of truth values (e.g., {{1, 1}, {0, 1}})
      if (arg1.isListOfLists()) {
        IAST matrix = (IAST) arg1;
        for (int i = 1; i <= matrix.argSize(); i++) {
          IExpr rowExpr = matrix.get(i);
          if (rowExpr.isList()) {
            IAST row = (IAST) rowExpr;
            if (row.argSize() != n) {
              return printInvalidSpecification(ast, engine);
            }
            long k = 0L;
            for (int j = 1; j <= row.argSize(); j++) {
              k <<= 1;
              IExpr value = row.get(j);
              if (value.isTrue() || value.isInteger() && ((IInteger) value).isOdd()) {
                // a number counts modulo 2
                k |= 1L;
              } else if (!value.isFalse() && !value.isInteger()) {
                return printInvalidSpecification(ast, engine);
              }
            }
            kValues.add(k);
          } else {
            return printInvalidSpecification(ast, engine);
          }
        }
      } else if (arg1.isInteger()) {
        // Single integer k
        long k = arg1.toLongDefault();
        if (k == Long.MIN_VALUE || k < 0L && n >= 62) {
          return F.NIL;
        }
        if (n < 62) {
          // the indices count modulo 2^n
          k &= (1L << n) - 1L;
        }
        kValues.add(k);
      } else if (arg1.isList()) {
        // List of integers {k1, k2, ...}
        IAST kList = (IAST) arg1;
        for (int i = 1; i <= kList.argSize(); i++) {
          IExpr kExpr = kList.get(i);
          if (kExpr.isInteger()) {
            long k = kExpr.toLongDefault();
            if (k == Long.MIN_VALUE || k < 0L && n >= 62) {
              return F.NIL;
            }
            if (n < 62) {
              k &= (1L << n) - 1L;
            }
            kValues.add(k);
          } else {
            return printInvalidSpecification(ast, engine);
          }
        }
      } else {
        // Invalid specification (e.g. Boolean Formula)
        return printInvalidSpecification(ast, engine);
      }

      // Build logic formula trees utilizing LogicNG
      FormulaFactory factory = new FormulaFactory();
      Variable[] variables = new Variable[n];
      for (int i = 0; i < n; i++) {
        variables[i] = factory.variable(vars.get(i + 1).toString());
      }

      List<Formula> outerFormulas = new ArrayList<>();
      for (long k : kValues) {
        Formula[] innerFormulas = new Formula[n];
        for (int i = 1; i <= n; i++) {
          boolean bit = ((k >> (n - i)) & 1L) == 1L;
          Variable var = variables[i - 1];
          innerFormulas[i - 1] = bit ? var : factory.not(var);
        }
        if (isMinterm) {
          outerFormulas.add(factory.and(innerFormulas));
        } else {
          outerFormulas.add(factory.or(innerFormulas));
        }
      }

      Formula resultFormula;
      if (isMinterm) {
        resultFormula = factory.or(outerFormulas);
      } else {
        resultFormula = factory.and(outerFormulas);
      }

      // Return a Compiled BDD BooleanFunction object directly if requested
      if (returnFunction) {
        return BDDExpr.newInstance(resultFormula.bdd(), true);
      }

      // Process minimization
      LogicFormula lf = new LogicFormula(variables);
      IExpr result;
      if (isMinterm) {
        result = lf.factorSimplifyDNF(resultFormula);
      } else {
        result = lf.factorSimplifyCNF(resultFormula);
      }

      return result;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class BooleanMaxterms extends BooleanMinterms {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return inForm(ast, minMaxtermsEval(ast, engine, false), "CNF");
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class BooleanTable extends AbstractFunctionEvaluator {
    private static class BooleanTableFormula {
      public IAST variables;
      public IASTAppendable resultList;
      public EvalEngine engine;

      public BooleanTableFormula(IAST variables, EvalEngine engine) {
        this.variables = variables;
        this.resultList = F.ListAlloc(variables.size());
        this.engine = engine;
      }

      public final IExpr evalSymbolTrue(IExpr expr) {
        if (expr instanceof BDDExpr) {
          expr = variables.setAtCopy(0, expr);
        }
        IExpr result = engine.evaluate(expr);
        return result;
      }

      public IAST booleanTableRecursive(IExpr expr, int position) {
        if (variables.size() <= position) {
          if (expr.isList()) {
            resultList.append(F.mapList((IAST) expr, x -> evalSymbolTrue(x)));
          } else {
            resultList.append(evalSymbolTrue(expr));
          }
          return resultList;
        }
        IExpr sym = variables.get(position);
        if (sym.isBuiltInSymbol() || !sym.isVariable()) {
          throw new ArgumentTypeException(
              Errors.getMessage("setraw", F.list(sym), EvalEngine.get()));
        }
        if (sym.isSymbol()) {
          ISymbol symbol = (ISymbol) sym;
          IExpr oldSymbolValue = symbol.assignedValue();
          try {
            symbol.assignValue(S.True, false);
            booleanTableRecursive(expr, position + 1);
          } finally {
            symbol.clearValue(oldSymbolValue);
          }
          try {
            symbol.assignValue(S.False, false);
            booleanTableRecursive(expr, position + 1);
          } finally {
            symbol.clearValue(oldSymbolValue);
          }
          return resultList;
        }
        return F.NIL;
      }
    }

    private static class BooleanTableBDD {
      public IASTAppendable slotValues;
      public IASTAppendable resultList;
      public EvalEngine engine;

      public BooleanTableBDD(int numberOfSlots, EvalEngine engine) {
        this.resultList = F.ListAlloc(numberOfSlots);
        this.slotValues = F.ListAlloc(numberOfSlots);
        for (int i = 0; i < numberOfSlots; i++) {
          this.slotValues.append(S.True);
        }
        this.engine = engine;
      }

      private final IExpr evalSlotTrue(BDDExpr expr) {
        return slotValues.setAtCopy(0, expr).eval(engine);
      }

      public IAST booleanTableBDDRecursive(BDDExpr expr, int position) {
        if (slotValues.size() <= position) {
          resultList.append(evalSlotTrue(expr));
          return resultList;
        }
        int slotNumber = position;
        IExpr value = slotValues.get(slotNumber);
        try {
          slotValues.set(slotNumber, S.True);
          booleanTableBDDRecursive(expr, position + 1);
        } finally {
          slotValues.set(slotNumber, value);
        }
        try {
          slotValues.set(slotNumber, S.False);
          booleanTableBDDRecursive(expr, position + 1);
        } finally {
          slotValues.set(slotNumber, value);
        }
        return resultList;
      }
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1() instanceof BDDExpr) {
        BDDExpr bddExpr = (BDDExpr) ast.arg1();
        final int n;
        if (ast.isAST2()) {
          IAST variables = ast.arg2().makeList();
          n = variables.argSize();
        } else {
          BDD bdd = bddExpr.toData();
          List<Variable> variableOrder = bdd.getVariableOrder();
          n = variableOrder.size();
        }
        BooleanTableBDD btp = new BooleanTableBDD(n, engine);
        return btp.booleanTableBDDRecursive(bddExpr, 1);
      }
      if (ast.isAST1() && ast.arg1().isAST(S.Function, 2)) {
        // a pure function: the slots are its variables
        IExpr body = ast.arg1().first();
        int n = BooleanVariables.numberOfSlots(body);
        if (n >= 0) {
          IAST slots = F.mapRange(1, n + 1, i -> F.Slot(i));
          return substitutionTable(body, F.list(slots), 1, F.CEmptyList, engine);
        }
      }
      final IAST variables;
      if (ast.argSize() >= 2) {
        variables = ast.arg2().makeList();
      } else {
        variables = booleanVariablesOf(ast.arg1());
      }
      if (ast.argSize() > 2 || !variables.forAll(IExpr::isSymbol)) {
        // variables like x(1), or one list of variables for each level of the table
        IASTAppendable levels = F.ListAlloc(ast.argSize());
        for (int i = 2; i < ast.size(); i++) {
          levels.append(ast.get(i).makeList());
        }
        if (levels.isEmpty()) {
          levels.append(variables);
        }
        return substitutionTable(ast.arg1(), levels, 1, F.CEmptyList, engine);
      }
      BooleanTableFormula btp = new BooleanTableFormula(variables, engine);
      return btp.booleanTableRecursive(ast.arg1(), 1);
    }

    /** The variables of a formula or of all formulas of a list. */
    private static IAST booleanVariablesOf(IExpr expr) {
      if (!expr.isList()) {
        return BooleanVariables.booleanVariables(expr);
      }
      IASTAppendable or = F.ast(S.Or, expr.argSize());
      or.appendArgs((IAST) expr);
      return BooleanVariables.booleanVariables(or);
    }

    /**
     * The values of <code>expr</code> for all combinations of <code>True</code> and
     * <code>False</code> of the variables of <code>levels</code>, which are substituted: one list
     * of values for each combination of the variables of the outer levels.
     *
     * @param rules the values of the variables of the outer levels
     */
    private static @AllowNIL IExpr substitutionTable(IExpr expr, IAST levels, int level, IAST rules,
        EvalEngine engine) {
      IAST variables = (IAST) levels.get(level);
      int n = variables.argSize();
      if (n > 20) {
        // the table would have more than a million entries
        return F.NIL;
      }
      IASTAppendable table = F.ListAlloc(1 << n);
      for (int combination = 0; combination < (1 << n); combination++) {
        IASTAppendable values = F.ListAlloc(rules.argSize() + n);
        values.appendArgs(rules);
        for (int i = 0; i < n; i++) {
          // True before False, the first variable changing slowest
          boolean value = ((combination >> (n - 1 - i)) & 1) == 0;
          values.append(F.Rule(variables.get(i + 1), value ? S.True : S.False));
        }
        if (level == levels.argSize()) {
          table.append(engine.evaluate(F.subst(expr, values)));
        } else {
          IExpr inner = substitutionTable(expr, levels, level + 1, values, engine);
          if (inner.isNIL()) {
            return F.NIL;
          }
          table.append(inner);
        }
      }
      return table;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static class BooleanVariables extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr result = booleanVariables(arg1);
      if (result.isEmptyList()) {
        arg1 = engine.evaluate(arg1);
        if (arg1.isPureFunction() && arg1.size() > 1) {
          int n = numberOfSlots(arg1.first());
          if (n >= 0) {
            return F.ZZ(n);
          }
          return Errors.printMessage(S.BooleanVariables, "bfun", F.List(ast), engine);
        }
        if (arg1 instanceof BDDExpr) {
          return F.ZZ(((BDDExpr) arg1).toData().getVariableOrder().size());
        }
        result = booleanVariables(arg1);
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /**
     * The number of arguments of the pure function with the boolean expression <code>body</code>:
     * the highest slot number, or 0 if the body is <code>True</code> or <code>False</code>.
     *
     * @return <code>-1</code> if <code>body</code> is no boolean expression in slots
     */
    private static int numberOfSlots(IExpr body) {
      if (body.isTrue() || body.isFalse()) {
        return 0;
      }
      try {
        return VariablesSet.highestSlotNumber(body);
      } catch (NoEvalException nee) {
        return -1;
      }
    }

    private static IAST booleanVariables(final IExpr expr) {
      VariablesSet eVar = new VariablesSet();
      eVar.addBooleanVarList(expr);
      return eVar.getVarList();
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static class Equal extends AbstractFunctionEvaluator implements IComparatorFunction {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr special = undefinedOrSparse(ast, engine);
      if (special.isPresent() || isSparseComparison(ast)) {
        return special;
      }

      if (ast.size() > 2) {
        IExpr.COMPARE_TERNARY b = IExpr.COMPARE_TERNARY.UNDECIDABLE;
        if (ast.isAST2()) {
          IObjectArithmetic arithmetic = IObjectArithmetic.of(ast.arg1());
          if (arithmetic == null) {
            arithmetic = IObjectArithmetic.of(ast.arg2());
          }
          if (arithmetic != null) {
            // objects of an optional module, such as music objects, compare in their own way
            IExpr result = arithmetic.equal(ast.arg1(), ast.arg2(), engine);
            if (result.isPresent()) {
              return result;
            }
          }
          return equalNIL(ast.arg1(), ast.arg2(), engine);
        }
        // a chain is True only if every pair is equal; an undecided pair keeps all arguments
        boolean allTrue = true;
        IExpr arg1 = F.expandAll(ast.arg1(), true, true);
        for (int i = 2; i < ast.size(); i++) {
          IExpr arg2 = F.expandAll(ast.get(i), true, true);
          b = arg1.equalTernary(arg2, engine);
          if (b == IExpr.COMPARE_TERNARY.FALSE) {
            return S.False;
          } else if (b != IExpr.COMPARE_TERNARY.TRUE) {
            allTrue = false;
          }
          arg1 = arg2;
        }
        return allTrue ? S.True : F.NIL;
      }
      return S.True;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    /**
     * <code>Undefined</code> if an argument is <code>Undefined</code>; the comparison of a sparse
     * array and a list, or of two sparse arrays, by their elements.
     *
     * @param ast an <code>Equal(...)</code> or <code>Unequal(...)</code> call
     * @return {@link F#NIL} if the arguments are neither
     */
    static @AllowNIL IExpr undefinedOrSparse(final IAST ast, EvalEngine engine) {
      if (ast.exists(x -> x == S.Undefined)) {
        return S.Undefined;
      }
      if (!ast.isAST2()) {
        return F.NIL;
      }
      IExpr a1 = ast.arg1();
      IExpr a2 = ast.arg2();
      if (isSparseComparison(ast)) {
        if (a1 instanceof SparseArrayExpr && a2 instanceof SparseArrayExpr) {
          final IExpr.COMPARE_TERNARY equal = ((SparseArrayExpr) a1).equalNumbers(
              (SparseArrayExpr) a2, (x, y) -> engine.evalTrue(F.Equal(x, y)));
          if (equal != IExpr.COMPARE_TERNARY.UNDECIDABLE) {
            return F.booleSymbol((equal == IExpr.COMPARE_TERNARY.TRUE) == (ast.head() == S.Equal));
          }
        }
        final IExpr result =
            engine.evaluate(F.binaryAST2(ast.head(), a1.normal(false), a2.normal(false)));
        // an undecided comparison keeps the sparse arrays
        return result.isTrue() || result.isFalse() ? result : F.NIL;
      }
      return F.NIL;
    }

    /** Whether <code>ast</code> compares a sparse array with a list or another sparse array. */
    static boolean isSparseComparison(final IAST ast) {
      return ast.isAST2() && ast.exists(IExpr::isSparseArray)
          && ast.forAll(x -> x.isSparseArray() || x.isList());
    }

    private static IExpr equalNIL(final IExpr a1, final IExpr a2, EvalEngine engine) {
      IExpr[] expanded = new IExpr[2];
      IExpr result = decideEqual(a1, a2, engine, expanded);
      // an undecided equation keeps both sides as written: 7*x==0 isn't x==0 modulo 7
      return result;
    }

    /**
     * Decide <code>a1 == a2</code> for quantities, exact numbers and strings, by comparing the
     * expanded arguments and with the assumptions of the evaluation engine.
     *
     * @param expanded receives the expanded arguments <code>{arg1, arg2}</code> if the equation
     *        is not decided and may still be simplified; stays empty for two quantities
     * @return {@link S#True}, {@link S#False} or {@link F#NIL} if the equation is not decided
     */
    static @AllowNIL IExpr decideEqual(final IExpr a1, final IExpr a2, EvalEngine engine,
        IExpr[] expanded) {
      if (a1.isQuantity() && a2.isQuantity()) {
        IExpr result = BooleanFunctions.quantityEquals((IAST) a1, (IAST) a2);
        if (result.isNIL()
            && org.matheclipse.core.units.QuantityOps.incompatibleUnits((IAST) a1, (IAST) a2)) {
          // Invalid comparison of quantities `1` and `2` with incompatible units.
          Errors.printMessage(S.Equal, "nordq", F.list(a1, a2), engine);
        }
        return result;
      }
      if (a1.isQuantity() || a2.isQuantity()) {
        IAST quantity = (IAST) (a1.isQuantity() ? a1 : a2);
        IExpr other = a1.isQuantity() ? a2 : a1;
        IExpr result =
            org.matheclipse.core.units.QuantityOps.equalsNumber(quantity, other, engine);
        if (result.isPresent()) {
          return result;
        }
        if (org.matheclipse.core.units.QuantityOps.dimensionedAgainstNumber(quantity, other)) {
          // Comparison of `1` and `2` is invalid.
          Errors.printMessage(S.Equal, "nord2", F.list(a1, a2), engine);
          return F.NIL;
        }
      }
      if ((a1.isExactNumber() || a1.isString()) && (a2.isExactNumber() || a2.isString())) {
        return a1.equals(a2) ? S.True : S.False;
      }
      if ((a1.isOutOfRange() && a2.isNumber()) || (a1.isNumber() && a2.isOutOfRange())
          || (a1.isOverflow() && a2.isUnderflow()) || (a1.isUnderflow() && a2.isOverflow())) {
        // a magnitude beyond the range of numbers differs from every number
        return S.False;
      }
      final IExpr arg1 = a1.isNumber() ? a1 : engine.evaluate(F.expandAll(a1, true, true));
      final IExpr arg2 = a2.isNumber() ? a2 : engine.evaluate(F.expandAll(a2, true, true));
      IExpr.COMPARE_TERNARY b = arg1.equalTernary(arg2, engine);
      if (b == IExpr.COMPARE_TERNARY.FALSE) {
        return S.False;
      }
      if (b == IExpr.COMPARE_TERNARY.TRUE) {
        return S.True;
      }
      IExpr temp = checkPolynomialAssumptions(arg1, arg2, engine);
      if (temp.isPresent()) {
        return temp;
      }
      if (checkUnequalAssumptions(arg1, arg2, engine)) {
        return S.False;
      }
      expanded[0] = arg1;
      expanded[1] = arg2;
      return F.NIL;
    }

    /**
     * Decide the equation <code>arg1 == arg2</code> with the polynomial equations of the
     * assumptions.
     *
     * <p>
     * The assumptions force the polynomials <code>g1,...,gn</code> of
     * {@link IAssumptions#zeroPolynomials()} to vanish, so only the points of the variety
     * <code>V</code> of those polynomials are considered. Dividing <code>p = arg1-arg2</code> by
     * them gives <code>p = q1*g1 + ... + qn*gn + r</code>, and because every <code>gi</code> is
     * <code>0</code> on <code>V</code> the polynomial <code>p</code> equals its remainder
     * <code>r</code> there. A remainder of <code>0</code> therefore proves the equation and a
     * remainder which is a constant unequal <code>0</code> disproves it. For any other remainder
     * nothing is decided, because it may or may not vanish somewhere on <code>V</code>.
     *
     * @param arg1
     * @param arg2
     * @param engine
     * @return {@link S#True} or {@link S#False} if the equation could be decided, {@link F#NIL}
     *         otherwise
     */
    static @AllowNIL IExpr checkPolynomialAssumptions(IExpr arg1, IExpr arg2, EvalEngine engine) {
      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions == null) {
        return F.NIL;
      }
      IAST zeroPolynomials = assumptions.zeroPolynomials();
      if (zeroPolynomials.argSize() == 0) {
        return F.NIL;
      }
      IExpr difference = engine.evaluate(F.Subtract(arg1, arg2));
      if (difference.isNumber()) {
        return F.NIL;
      }
      IAST variables = new VariablesSet(F.List(difference, zeroPolynomials)).getVarList();
      if (variables.argSize() == 0) {
        return F.NIL;
      }
      if (!S.PolynomialQ.ofQ(engine, difference, variables)
          || zeroPolynomials.exists(g -> !S.PolynomialQ.ofQ(engine, g, variables))) {
        return F.NIL;
      }
      IExpr reduced = S.PolynomialReduce.of(engine, difference, zeroPolynomials, variables);
      if (reduced.isList2()) {
        IExpr remainder = reduced.second();
        if (remainder.isZero()) {
          return S.True;
        }
        if (remainder.isNumber()) {
          return S.False;
        }
      }
      return F.NIL;
    }
  }

  private static final class Equivalent extends AbstractFunctionEvaluator
      implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      if (ast.isAST0() || ast.isAST1()) {
        return S.True;
      }
      IASTAppendable result = ast.copyHead();
      IExpr last = F.NIL;
      IExpr boole = F.NIL;
      boolean evaled = false;

      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        if (arg.isFalse()) {
          if (boole.isNIL()) {
            boole = S.False;
          } else if (boole.isTrue()) {
            return S.False;
          }
          evaled = true;
        } else if (arg.isTrue()) {
          if (boole.isNIL()) {
            boole = S.True;
          } else if (boole.isFalse()) {
            return S.False;
          }
          evaled = true;
        } else {
          if (!last.equals(arg)) {
            result.append(arg);
          } else {
            evaled = true;
          }

          last = arg;
        }
      }
      if (evaled) {
        if (result.isAST0()) {
          if (boole.isPresent()) {
            return S.True;
          }
        } else if (result.isAST1() && boole.isNIL()) {
          return S.True;
        }
        if (boole.isPresent()) {
          result = result.apply(S.And);
          if (boole.isTrue()) {
            return result;
          } else {
            return result.mapThread(F.Not(F.Slot1), 1);
          }
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS);
    }
  }

  /**
   * Evaluate the arguments of a held quantifier <code>head(x, expr)</code> or <code>head(x, expr,
   * cond)</code>. In the two argument form the quantifier is dropped if <code>expr</code> is free
   * of the variables.
   *
   * @param ast the quantifier
   * @param head {@link S#Exists} or {@link S#ForAll}
   * @param engine the evaluation engine
   * @return {@link F#NIL} if nothing was evaluated
   */
  private static @AllowNIL IExpr evaluateQuantifier(final IAST ast, IBuiltInSymbol head,
      EvalEngine engine) {
    IExpr x = ast.arg1();
    IAST vars = x.makeList();
    for (IExpr v : vars) {
      if (!isQuantifierVariable(v)) {
        // `1` is not a valid variable.
        return Errors.printMessage(head, "ivar", F.list(v), engine);
      }
    }
    // the variables are local: a value of a symbol of the same name doesn't reach the body
    IASTAppendable locals = F.ListAlloc(vars.argSize());
    IASTAppendable back = F.ListAlloc(vars.argSize());
    for (IExpr v : vars) {
      ISymbol local = F.Dummy(v.isSymbol() ? ((ISymbol) v).getSymbolName() : "x");
      locals.append(F.Rule(v, local));
      back.append(F.Rule(local, v));
    }
    boolean evaled = false;
    IExpr expr = evaluateLocally(ast.arg2(), locals, back, engine);
    if (expr.isPresent()) {
      evaled = true;
    } else {
      expr = ast.arg2();
    }
    IExpr arg3 = F.NIL;
    if (ast.isAST3()) {
      arg3 = evaluateLocally(ast.arg3(), locals, back, engine);
      if (arg3.isPresent()) {
        evaled = true;
      } else {
        arg3 = ast.arg3();
      }
    }
    final IExpr body = expr;
    final IExpr condition = arg3;
    IAST used = vars.select(v -> !body.isFree(v, true) || (condition.isPresent() && !condition.isFree(v, true)));
    if (used.argSize() == 0) {
      if (!ast.isAST3()) {
        return expr;
      }
      // head(x, cond, expr) is head(x, cond && expr) for Exists and head(x, cond => expr) for
      // ForAll
      return engine.evaluate(head == S.Exists ? F.And(expr, arg3) : F.Implies(expr, arg3));
    }
    if (used.argSize() > 0 && used.argSize() < vars.argSize()) {
      // a variable which occurs nowhere is dropped
      x = x.isList() ? used : used.arg1();
      evaled = true;
    }
    if (!evaled) {
      return F.NIL;
    }
    return ast.isAST3() ? F.ternaryAST3(head, x, expr, arg3) : F.binaryAST2(head, x, expr);
  }

  /**
   * A symbol without the constant attribute, the imaginary unit, a square root or an expression
   * like <code>x(1)</code> or <code>f(t)</code>, but no sum, product or other power.
   */
  private static boolean isQuantifierVariable(IExpr v) {
    if (v.isSymbol()) {
      return v.isVariable();
    }
    if (v.isImaginaryUnit()) {
      // the imaginary unit is a symbol in the input
      return true;
    }
    if (v.isPlus() || v.isTimes()) {
      return false;
    }
    if (v.isPower()) {
      // a square root, but no other power, is a variable
      return v.exponent().isRational() && v.exponent().equals(F.C1D2);
    }
    return v.isAST() && v.head().isSymbol();
  }

  /**
   * Evaluate <code>expr</code> with the quantified variables replaced by local symbols.
   *
   * @return {@link F#NIL} if nothing changed
   */
  private static @AllowNIL IExpr evaluateLocally(IExpr expr, IAST locals, IAST back,
      EvalEngine engine) {
    IExpr local = expr.replaceAll(locals).orElse(expr);
    IExpr result = engine.evaluate(local);
    result = result.replaceAll(back).orElse(result);
    return result.equals(expr) ? F.NIL : result;
  }

  private static final class Exists extends AbstractCoreFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evaluateQuantifier(ast, S.Exists, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class ForAll extends AbstractCoreFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return evaluateQuantifier(ast, S.ForAll, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * A value which has no place in the order of the real numbers: a non-real number, a numeric
   * expression with a non-zero imaginary part such as <code>I*Sqrt(2)</code>,
   * <code>ComplexInfinity</code> or an infinity of a non-real direction. A symbolic expression
   * isn't one: it may still become a real number.
   */
  static boolean isNonRealValue(IExpr x, EvalEngine engine) {
    if (x.isNumber()) {
      return !x.isReal();
    }
    if (!x.isAST()) {
      return false;
    }
    if (x.isDirectedInfinity()) {
      return x.isComplexInfinity() || (!x.isInfinity() && !x.isNegativeInfinity()
          && isNonRealValue(x.first(), engine));
    }
    if (x.isRealResult() || !x.isNumericFunction(false)) {
      return false;
    }
    try (MachineUnderflow.Quiet quiet = engine.machineUnderflow().quiet()) {
      final IExpr numeric = engine.evalQuiet(F.N(x));
      return numeric.isNumber() && !numeric.isReal() && !((INumber) numeric).im().isFuzzyZero();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return false;
    }
  }

  /** A number, a numeric expression or an infinity. */
  private static boolean isNumericOrInfinity(IExpr x) {
    return x.isNumber() || x.isDirectedInfinity() || (x.isAST() && x.isNumericFunction(false));
  }

  /**
   * Print the message for an undecided comparison of two numeric values of which one is not a real
   * number. A symbolic operand compares nothing and gets no message.
   *
   * @return <code>true</code> if the message was printed
   */
  private static boolean printInvalidComparison(ISymbol head, IExpr arg1, IExpr arg2,
      EvalEngine engine) {
    if (arg1.isQuantity() && arg2.isQuantity()) {
      if (org.matheclipse.core.units.QuantityOps.incompatibleUnits((IAST) arg1, (IAST) arg2)) {
        // Invalid comparison of quantities `1` and `2` with incompatible units.
        Errors.printMessage(head, "nordq", F.list(arg1, arg2), engine);
        return true;
      }
      return false;
    }
    if (arg1.isQuantity() || arg2.isQuantity()) {
      if (org.matheclipse.core.units.QuantityOps
          .dimensionedAgainstNumber((IAST) (arg1.isQuantity() ? arg1 : arg2),
              arg1.isQuantity() ? arg2 : arg1)) {
        // Comparison of `1` and `2` is invalid.
        Errors.printMessage(head, "nord2", F.list(arg1, arg2), engine);
        return true;
      }
      return false;
    }
    if (isNumericOrInfinity(arg1) && isNumericOrInfinity(arg2)) {
      final IExpr nonReal =
          isNonRealValue(arg1, engine) ? arg1 : isNonRealValue(arg2, engine) ? arg2 : F.NIL;
      if (nonReal.isPresent()) {
        // Invalid comparison with `1` attempted.
        Errors.printMessage(head, "nord", F.list(nonReal), engine);
        return true;
      }
    }
    return false;
  }

  /** A number literal with a nonzero imaginary part. */
  private static boolean isNonRealNumber(IExpr arg) {
    return arg.isNumber() && !arg.isReal() && !((INumber) arg).im().isZero();
  }

  private static class Greater extends AbstractCoreFunctionEvaluator
      implements ITernaryComparator, IComparatorFunction, IEvaluatedArguments {

    @Override
    public boolean isEvaluatedArgument(IAST ast, int position) {
      // the comparison evaluates two or more arguments itself, after nested comparisons are
      // flattened; a single one may stand for several: x = Sequence(2, 1); Less(x)
      return ast.argSize() == 1;
    }

    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    public static final Greater CONST = new Greater();

    protected IExpr checkAssumptions(IExpr arg1, IExpr arg2) {
      if (arg2.isNegative()) {
        if (arg1.isNonNegativeResult()) {
          return S.True;
        }
      } else if (arg2.isPositive()) {
        if (arg1.isNegativeResult() || arg1.isZero()) {
          return S.False;
        }
      } else if (arg2.isZero()) {
        if (arg1.isPositiveResult()) {
        // CPD-ON
          return S.True;
        }
        if (arg1.isNegativeResult()) {
          return S.False;
        }
      }
      IReal a2 = arg2.evalReal();
      if (a2 != null && !arg1.hasComplexNumber()) {
        if (AbstractAssumptions.assumeGreaterThan(arg1, arg2)) {
          return S.True;
        }
        if (AbstractAssumptions.assumeLessThan(arg1, arg2)) {
          return S.False;
        }
      }
      IReal a1 = arg1.evalReal();
      if (a1 != null && !arg2.hasComplexNumber()) {
        if (AbstractAssumptions.assumeLessThan(arg2, arg1)) {
          return S.True;
        }
        if (AbstractAssumptions.assumeGreaterThan(arg2, arg1)) {
          return S.False;
        }
      }
      return compareDifference(arg1, arg2, true);
    }

    /**
     * Decide <code>arg1 &gt; arg2</code> resp. <code>arg1 &gt;= arg2</code> through the difference
     * <code>arg1-arg2</code>.
     *
     * <p>
     * A relational assumption between two expressions of which neither is a number has no symbol it
     * could be attached to, so it is recorded for the difference instead: the assumption
     * <code>a&gt;b</code> is stored as <code>a-b&gt;0</code>. Assumptions of that shape are
     * therefore answered by building the same difference here.
     *
     * @param arg1
     * @param arg2
     * @param strict if <code>true</code> decide the strict relation <code>arg1 &gt; arg2</code>,
     *        otherwise the non-strict relation <code>arg1 &gt;= arg2</code>
     * @return {@link S#True} or {@link S#False} if the relation can be decided, {@link F#NIL}
     *         otherwise
     */
    protected static @AllowNIL IExpr compareDifference(IExpr arg1, IExpr arg2, boolean strict) {
      if (arg1.isNumericFunction(true) && arg2.isNumericFunction(true)) {
        // a relation between two numbers is already decided by compareTernary()
        return F.NIL;
      }
      if ((arg1.isDirectedInfinity() && !arg2.isRealResult())
          || (arg2.isDirectedInfinity() && !arg1.isRealResult())) {
        // Infinity-r is Infinity for every finite r, also for one which isn't real: only a real r
        // is below Infinity
        return F.NIL;
      }
      IExpr difference = F.eval(F.Subtract(arg1, arg2));
      if (difference.isZero()) {
        // equal arguments are decided by compareTernary()
        return F.NIL;
      }
      if (strict) {
        if (difference.isPositiveResult()) {
          return S.True;
        }
        if (difference.isNonPositiveResult()) {
          return S.False;
        }
      } else {
        if (difference.isNonNegativeResult()) {
          return S.True;
        }
        if (difference.isNegativeResult()) {
          return S.False;
        }
      }
      return F.NIL;
    }

    /**
     * Lower/upper bound of an operand together with the information whether each bound belongs to
     * the value range. A real number is treated as the degenerate closed interval
     * <code>[x,x]</code>.
     */
    protected static final class Bounds {
      final IExpr lower;
      final IExpr upper;
      final boolean lowerClosed;
      final boolean upperClosed;

      Bounds(IExpr lower, boolean lowerClosed, boolean upperClosed, IExpr upper) {
        this.lower = lower;
        this.lowerClosed = lowerClosed;
        this.upperClosed = upperClosed;
        this.upper = upper;
      }
    }

    /**
     * Extract the bounds of an <code>IntervalData</code> with a single sub-interval, or of a real
     * number. Returns <code>null</code> if the expression has no such bounds.
     */
    protected static Bounds boundsOf(IExpr expr) {
      if (expr.isIntervalData() && expr.size() == 2) {
        IExpr sub = expr.first();
        if (sub.isList4()) {
          IAST subList = (IAST) sub;
          return new Bounds(subList.arg1(), subList.arg2() == S.LessEqual,
              subList.arg3() == S.LessEqual, subList.arg4());
        }
        return null;
      }
      if (expr.isReal()) {
        return new Bounds(expr, true, true, expr);
      }
      return null;
    }

    /**
     * Ternary comparison of two <code>IntervalData</code> bound pairs for the strict
     * <code>Greater</code> relation, taking open/closed bounds into account. Unlike
     * <code>Interval</code>, touching bounds can be decided when at least one of them is open:
     * <code>(1,2) &gt; ...</code> excludes the touching value.
     */
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalDataTernary(Bounds b0, Bounds b1) {
      if (b0.lower.greaterThan(b1.upper).isTrue()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      }
      if (b0.lower.equals(b1.upper) && (!b0.lowerClosed || !b1.upperClosed)) {
        // the intervals only touch and the touching value is excluded on at least one side
        return IExpr.COMPARE_TERNARY.TRUE;
      }
      if (b0.upper.lessThan(b1.lower).isTrue() || b0.upper.equals(b1.lower)) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }

    /**
     * Ternary comparison of two intervals for the inclusive <code>&gt;=</code> relation of
     * <code>GreaterEqual</code> and <code>LessEqual</code> (which swaps its arguments):
     * <code>lower0 &gt;= upper1</code> makes the relation True, touching allowed.
     */
    protected static IExpr.COMPARE_TERNARY inclusiveIntervalTernary(final IExpr lower0,
        final IExpr upper0, final IExpr lower1, final IExpr upper1) {
      if (lower0.greaterEqualThan(upper1).isTrue()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      } else if (upper0.lessThan(lower1).isTrue()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }

    /**
     * Ternary comparison of two <code>IntervalData</code> bound pairs for the inclusive
     * <code>&gt;=</code> relation: touching bounds still satisfy it for every pair of values,
     * unless one of the touching bounds is open.
     */
    protected static IExpr.COMPARE_TERNARY inclusiveIntervalDataTernary(Bounds b0, Bounds b1) {
      if (b0.lower.greaterEqualThan(b1.upper).isTrue()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      }
      if (b0.upper.lessThan(b1.lower).isTrue()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (b0.upper.equals(b1.lower) && (!b0.upperClosed || !b1.lowerClosed)) {
        // b0 lies strictly below b1, so ">=" never holds
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }

    /**
     * Ternary comparison of two intervals for the strict <code>Greater</code> relation. The
     * <code>GreaterEqual</code> / <code>LessEqual</code> subclasses override this with an inclusive
     * variant so that touching intervals (e.g. <code>[1,2]</code> and <code>[2,3]</code>) compare
     * as <code>True</code>.
     */
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalTernary(final IExpr lower0,
        final IExpr upper0, final IExpr lower1, final IExpr upper1) {
      if (lower0.greaterThan(upper1).isTrue()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      } else {
        if (upper0.lessThan(lower1).isTrue()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
      }
      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }

    @Override
    public IExpr.COMPARE_TERNARY compareTernary(final IExpr a0, final IExpr a1) {
      IExpr[] dimensionless = org.matheclipse.core.units.QuantityOps.dimensionlessOperands(a0, a1,
          EvalEngine.get());
      if (dimensionless != null) {
        // a dimensionless quantity is ordered as the number it stands for; not through the
        // overridden compareTernary(), which a subclass like Less calls with swapped arguments
        return greaterTernary(dimensionless[0], dimensionless[1]);
      }
      return greaterTernary(a0, a1);
    }

    /** Whether <code>a0 &gt; a1</code> holds. */
    private IExpr.COMPARE_TERNARY greaterTernary(final IExpr a0, final IExpr a1) {
      if (a0.equals(a1) && a0.isRealResult() && a1.isRealResult()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      if (a0.isIntervalData() || a1.isIntervalData()) {
        Bounds b0 = boundsOf(a0);
        Bounds b1 = boundsOf(a1);
        if (b0 != null && b1 != null) {
          return compareGreaterIntervalDataTernary(b0, b1);
        }
      }
      if (a0.isReal()) {
        if (a1.isReal()) {
          return compareReals((IReal) a0, (IReal) a1);
        } else if (a1.isInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        } else if (a1.isNegativeInfinity()) {
          return IExpr.COMPARE_TERNARY.TRUE;
        } else if (a1.isInterval1()) {
          return compareGreaterIntervalTernary(a0.lower(), a0.upper(), a1.lower(), a1.upper());
        }
      } else if (a1.isReal()) {
        if (a0.isInfinity()) {
          return IExpr.COMPARE_TERNARY.TRUE;
        } else if (a0.isNegativeInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        } else if (a0.isInterval1()) {
          return compareGreaterIntervalTernary(a0.lower(), a0.upper(), a1.lower(), a1.upper());
        }
      } else if (a0.isInfinity()) {
        if (a1.isInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
        if (a1.isRealResult() || a1.isNegativeInfinity()) {
          return IExpr.COMPARE_TERNARY.TRUE;
        }
      } else if (a0.isNegativeInfinity()) {
        if (a1.isNegativeInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
        if (a1.isRealResult() || a1.isInfinity()) {
          return IExpr.COMPARE_TERNARY.FALSE;
        }
      } else if (a1.isInfinity() && a0.isRealResult()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      } else if (a1.isNegativeInfinity() && a0.isRealResult()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      } else if (a0.isInterval1() && a1.isInterval1()) {
        return compareGreaterIntervalTernary(a0.lower(), a0.upper(), a1.lower(), a1.upper());
      } else if (a0.isQuantity() && a1.isQuantity()) {
        int comp = quantityCompareTo((IAST) a0, (IAST) a1);
        if (F.isNotPresent(comp)) {
          return IExpr.COMPARE_TERNARY.UNDECIDABLE;
        }
        return comp > 0 ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
      } else if (a0 instanceof IDataExpr && a1 instanceof IDataExpr) {
        // DateObject(...) and TimeObject(...) are ordered by their start instant
        IExpr comp = isLessRelation()
            ? DateTimeFunctions.compareDatePeriods(a1, a0, S.Less, EvalEngine.get())
            : DateTimeFunctions.compareDatePeriods(a0, a1, S.Greater, EvalEngine.get());
        if (comp.isPresent()) {
          int sign = isLessRelation() ? -comp.toIntDefault() : comp.toIntDefault();
          return sign > 0 ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
        }
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }

      if (a0.equals(a1) && a0.isRealResult() && a1.isRealResult() && !a0.isList()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }

      return IExpr.COMPARE_TERNARY.UNDECIDABLE;
    }

    private IAST createComparatorResult(IExpr lhs, IExpr rhs, boolean useOppositeHeader,
        ISymbol originalHead, ISymbol oppositeHead) {
      return F.binaryAST2(useOppositeHeader ? oppositeHead : originalHead, lhs, rhs);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.size() <= 2) {
        if (ast.isAST1() && ast.arg1().isUndefined()) {
          return S.Undefined;
        }
        return S.True;
      }

      IASTAppendable flattened;
      if ((flattened = EvalAttributes.flattenDeep(ast)).isPresent()) {
        ast = flattened;
      }
      if (ast instanceof IASTMutable) {
        IExpr temp = engine.evalAttributes((ISymbol) ast.head(), (IASTMutable) ast);
        if (temp.isPresent()) {
          return temp;
        }
      }

      IAST astEvaled = ast;
      if (astEvaled.isAST2()) {
        IExpr arg1 = astEvaled.arg1();
        IExpr arg2 = astEvaled.arg2();
        if (arg1.isUndefined() || arg2.isUndefined()) {
          return S.Undefined;
        }
        // two numeric operands are compared as they are: rewriting a<b to 0<b-a first would
        // hide the size of the operands, which the tolerance is relative to
        IExpr.COMPARE_TERNARY ternaryCompare = prepareCompare(arg1, arg2, engine);
        if (ternaryCompare == IExpr.COMPARE_TERNARY.FALSE) {
          return S.False;
        }
        if (ternaryCompare == IExpr.COMPARE_TERNARY.TRUE) {
          return S.True;
        }
        // the sides of DivideSides and MultiplySides stay as they were computed
        IExpr result = ast.hasFlag(Flag.BUILT_IN_EVALED) ? F.NIL : simplifyCompare(arg1, arg2);
        if (result.isPresent()) {
          return result;
        }
        // a non-real number has no order, also under assumptions: -I<Infinity isn't True because
        // the difference Infinity+I is Infinity. Assumptions say nothing about two numeric
        // constants, whose comparison was tried above: asking them again evaluates this comparison
        // once more
        IExpr assumed = assumedRelation(arg1, arg2, engine);
        if (assumed.isPresent()) {
          return assumed;
        }
        printInvalidComparison(ast.topHead(), arg1, arg2, engine);
        return F.NIL;
      }
      boolean evaled = false;

      IExpr.COMPARE_TERNARY[] cResult = new IExpr.COMPARE_TERNARY[astEvaled.size()];
      cResult[0] = IExpr.COMPARE_TERNARY.TRUE;
      IReal lastReal = null;
      boolean nonRealReported = false;
      for (int i = 1; i < astEvaled.argSize(); i++) {
        final IExpr arg = astEvaled.get(i);
        if (arg.isUndefined()) {
          return S.Undefined;
        }
        IExpr.COMPARE_TERNARY ternaryCompare = prepareCompare(arg, astEvaled.get(i + 1), engine);
        if (ternaryCompare == IExpr.COMPARE_TERNARY.UNDECIDABLE) {
          IExpr assumed = assumedRelation(arg, astEvaled.get(i + 1), engine);
          if (assumed.isTrue()) {
            ternaryCompare = IExpr.COMPARE_TERNARY.TRUE;
          } else if (assumed.isFalse()) {
            ternaryCompare = IExpr.COMPARE_TERNARY.FALSE;
          }
        }
        if (ternaryCompare == IExpr.COMPARE_TERNARY.FALSE) {
          return S.False;
        }
        if (ternaryCompare == IExpr.COMPARE_TERNARY.UNDECIDABLE && !nonRealReported) {
          // reported once, also if a pair of real numbers decides the chain later
          nonRealReported =
              printInvalidComparison(ast.topHead(), arg, astEvaled.get(i + 1), engine);
        }
        if (ternaryCompare == IExpr.COMPARE_TERNARY.TRUE) {
          evaled = true;
        }
        cResult[i] = ternaryCompare;
        if (arg.isReal()) {
          if (isTernaryFalse(lastReal, (IReal) arg, engine)) {
            return S.False;
          }
          lastReal = (IReal) arg;
        }
      }
      final IExpr lastArg = astEvaled.get(astEvaled.argSize());
      if (lastArg.isReal() && isTernaryFalse(lastReal, (IReal) lastArg, engine)) {
        return S.False;
      }
      cResult[astEvaled.argSize()] = IExpr.COMPARE_TERNARY.TRUE;
      if (!evaled) {
        return F.NIL;
      }
      int i = 2;
      evaled = false;
      IASTAppendable result = astEvaled.copyAppendable();
      for (int j = 1; j < astEvaled.size(); j++) {
        if (cResult[j - 1].and(cResult[j]) == IExpr.COMPARE_TERNARY.TRUE) {
          evaled = true;
          result.remove(i - 1);
          continue;
        }
        i++;
      }

      if (evaled) {
        if (result.size() <= 2) {
          return S.True;
        }
        return result;
      }
      return F.NIL;
    }

    /**
     * The relation between two neighbouring arguments under the assumptions of the engine.
     *
     * @return {@link F#NIL} if there are no assumptions or they don't decide the relation
     */
    private @AllowNIL IExpr assumedRelation(IExpr arg1, IExpr arg2, EvalEngine engine) {
      return engine.getAssumptions() != null && !isNonRealNumber(arg1) && !isNonRealNumber(arg2)
          && !(arg1.isNumericFunction(true) && arg2.isNumericFunction(true))
              ? checkAssumptions(arg1, arg2)
              : F.NIL;
    }

    private boolean isTernaryFalse(IReal lastArg, IReal currentArg, EvalEngine engine) {
      if (lastArg != null) {
        IExpr.COMPARE_TERNARY ternaryCompare = prepareCompare(lastArg, currentArg, engine);
        if (ternaryCompare == IExpr.COMPARE_TERNARY.FALSE) {
          return true;
        }
      }
      return false;
    }

    @Override
    public IExpr.COMPARE_TERNARY prepareCompare(IExpr a0, IExpr a1, EvalEngine engine) {
      if (a0.isOutOfRange() || a1.isOutOfRange()) {
        int c = compareOutOfRange(a0, a1);
        if (c != CompareUtil.NOT_COMPARABLE) {
          return relation(isLessRelation() ? -c : c);
        }
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      // two real numeric operands: the one three-way comparison Equal uses too
      int c = CompareUtil.compareNumeric(a0, a1, engine);
      if (c != CompareUtil.NOT_COMPARABLE) {
        return relation(isLessRelation() ? -c : c);
      }
      // infinities, intervals, quantities, dates
      try (MachineUnderflow.Quiet quiet = engine.machineUnderflow().quiet()) {
        if (!a0.isReal() && a0.isNumericFunction(true)) {
          a0 = engine.evalN(a0);
        }
        if (!a1.isReal() && a1.isNumericFunction(true)) {
          a1 = engine.evalN(a1);
        }
        return compareTernary(a0, a1);
      }
    }

    /**
     * Compare <code>Overflow()</code>, a magnitude above every number, or <code>Underflow()</code>,
     * a magnitude between 0 and every positive number, with a real number or with each other.
     *
     * @return <code>-1, 1</code> or {@link CompareUtil#NOT_COMPARABLE}
     */
    private static int compareOutOfRange(IExpr a0, IExpr a1) {
      if (a0.isOutOfRange() && a1.isOutOfRange()) {
        if (a0.isOverflow() == a1.isOverflow()) {
          return CompareUtil.NOT_COMPARABLE;
        }
        return a0.isOverflow() ? 1 : -1;
      }
      final boolean swapped = !a0.isOutOfRange();
      final IExpr outOfRange = swapped ? a1 : a0;
      final IExpr other = swapped ? a0 : a1;
      final int c;
      if (other.isInfinity()) {
        c = -1;
      } else if (other.isNegativeInfinity()) {
        c = 1;
      } else {
        // a real number or a real numeric constant like Pi
        final IReal real = other.isReal() ? (IReal) other : other.evalReal();
        if (real == null) {
          return CompareUtil.NOT_COMPARABLE;
        }
        c = outOfRange.isOverflow() || !real.isPositive() ? 1 : -1;
      }
      return swapped ? -c : c;
    }

    /** The answer for <code>c = -1, 0, 1</code> as the result of <code>first &gt; second</code>. */
    private IExpr.COMPARE_TERNARY relation(int c) {
      return c > 0 || (c == 0 && orEqual()) ? IExpr.COMPARE_TERNARY.TRUE
          : IExpr.COMPARE_TERNARY.FALSE;
    }

    /** <code>true</code> for Less and LessEqual. */
    protected boolean isLessRelation() {
      return false;
    }

    /** <code>true</code> for GreaterEqual and LessEqual: the relation holds for equal numbers. */
    protected boolean orEqual() {
      return false;
    }

    /**
     * The relation <code>a0 &gt; a1</code> (or <code>a0 &gt;= a1</code>) between two real numbers.
     * Less and LessEqual arrive here with their arguments swapped.
     */
    private IExpr.COMPARE_TERNARY compareReals(IReal a0, IReal a1) {
      if (a0.isNaN() || a1.isNaN()) {
        return IExpr.COMPARE_TERNARY.FALSE;
      }
      return relation(RealNumberComparison.compareWithTolerance(a0, a1));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    protected IExpr simplifyCompare(IExpr a1, IExpr a2) {
      return simplifyCompare(a1, a2, S.Greater, S.Less, true);
    }

    /** Whether the numeric expression is a complex number like <code>I</code> or (-1)^(1/3). */
    private static boolean isNonReal(IExpr number) {
      if (number.hasComplexNumber()) {
        return true;
      }
      if (number.isReal() || number.isFree(x -> x.isPower() && !x.exponent().isInteger(), false)) {
        return false;
      }
      final INumber value = number.evalNumber();
      return value != null && !value.isReal();
    }

    protected final @AllowNIL IExpr simplifyCompare(IExpr a1, IExpr a2, IBuiltInSymbol originalHead,
        IBuiltInSymbol oppositeHead, boolean setTrue) {
      if (a1.isInfinity() && a2.isInfinity()) {
        return S.False;
      }
      if (a1.isNegativeInfinity() && a2.isNegativeInfinity()) {
        return S.False;
      }
      IExpr lhs = F.NIL;
      IExpr rhs = F.NIL;
      boolean useOppositeHeader = false;
      if (a2.isNumericFunction(true)) {
        lhs = a1;
        rhs = a2;
      } else if (a1.isNumericFunction(true)) {
        lhs = a2;
        rhs = a1;
        useOppositeHeader = true;
      } else if (a1.isRealResult() && a2.isRealResult()) {
        lhs = F.eval(F.Subtract(a1, a2));
        rhs = F.C0;
        if (lhs.isReal()) {
          return createComparatorResult(lhs, rhs, useOppositeHeader, originalHead, oppositeHead);
        }
      }
      if (lhs.isAST()) {
        IAST lhsAST = (IAST) lhs;
        if (useOppositeHeader) {
          setTrue = !setTrue;
        }
        if (lhsAST.isInfinity() && rhs.isRealResult()) {
          return setTrue ? S.True : S.False;
        }
        if (lhsAST.isNegativeInfinity() && rhs.isRealResult()) {
          return setTrue ? S.False : S.True;
        }
        if (rhs.isInfinity() && lhsAST.isRealResult()) {
          return setTrue ? S.False : S.True;
        }
        if (rhs.isNegativeInfinity() && lhsAST.isRealResult()) {
          return setTrue ? S.True : S.False;
        }
        if (lhsAST.isTimes()) {
          IAST result = lhsAST.partitionTimes(x -> x.isNumericFunction(true), F.C0, F.C1, S.List);
          if (!result.arg1().isZero()) {
            if (isNonReal(result.arg1()) || result.arg2().hasComplexNumber()) {
              // I*x > 0 is no comparison of numbers: it stays as it is
              return F.NIL;
            }
            if (result.arg1().isNegative()) {
              useOppositeHeader = !useOppositeHeader;
            }
            rhs = rhs.divide(result.arg1());
            return createComparatorResult(result.arg2(), rhs, useOppositeHeader, originalHead,
                oppositeHead);
          }
        } else if (lhsAST.isPlus()) {
          IAST result = lhsAST.partitionPlus(x -> x.isNumericFunction(true), F.C0, F.C0, S.List);
          if (!result.arg1().isZero()) {
            if (isNonReal(result.arg1()) || result.arg2().hasComplexNumber()) {
              return F.NIL;
            }
            rhs = rhs.subtract(result.arg1());
            return createComparatorResult(result.arg2(), rhs, useOppositeHeader, originalHead,
                oppositeHead);
          }
        }
      }
      return F.NIL;
    }
  }

  private static final class GreaterEqual extends Greater {
    @Override
    protected boolean orEqual() {
      return true;
    }

    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    public static final GreaterEqual CONST = new GreaterEqual();

    @Override
    protected IExpr checkAssumptions(IExpr arg1, IExpr arg2) {
      if (arg2.isNegative()) {
        if (arg1.isNonNegativeResult()) {
          return S.True;
        }
      } else if (arg2.isPositive()) {
        if (arg1.isNegativeResult() || arg1.isZero()) {
          return S.False;
        }
      } else if (arg2.isZero()) {
      // CPD-ON
        if (arg1.isNonNegativeResult()) {
          return S.True;
        }
        if (arg1.isNegativeResult()) {
          return S.False;
        }
      }

      IReal a2 = arg2.evalReal();
      if (a2 != null && !arg1.hasComplexNumber()) {
        if (AbstractAssumptions.assumeGreaterEqual(arg1, arg2)) {
          return S.True;
        }
        if (AbstractAssumptions.assumeLessThan(arg1, arg2)) {
          return S.False;
        }
      }
      IReal a1 = arg1.evalReal();
      if (a1 != null && !arg2.hasComplexNumber()) {
        if (AbstractAssumptions.assumeLessThan(arg2, arg1)
            || AbstractAssumptions.assumeLessEqual(arg2, arg1)) {
          return S.True;
        }
        // arg2 == arg1 still satisfies arg1 >= arg2
        if (AbstractAssumptions.assumeGreaterThan(arg2, arg1)) {
          return S.False;
        }
      }
      // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
      return compareDifference(arg1, arg2, false);
    }

    @Override
    protected IExpr simplifyCompare(IExpr a1, IExpr a2) {
      if (a1.isInfinity() && a2.isInfinity()) {
        return S.True;
      }
      if (a1.isNegativeInfinity() && a2.isNegativeInfinity()) {
        return S.True;
      }
      return simplifyCompare(a1, a2, S.GreaterEqual, S.LessEqual, true);
    }

    @Override
    public IExpr.COMPARE_TERNARY compareTernary(final IExpr a0, final IExpr a1) {
      IExpr[] dimensionless = org.matheclipse.core.units.QuantityOps.dimensionlessOperands(a0, a1,
          EvalEngine.get());
      if (dimensionless != null) {
        // a dimensionless quantity is ordered as the number it stands for
        return compareTernary(dimensionless[0], dimensionless[1]);
      }
      if (a0.equals(a1) && a0.isRealResult() && a1.isRealResult()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      } else if (a0.isQuantity() && a1.isQuantity()) {
        int comp = quantityCompareTo((IAST) a0, (IAST) a1);
        if (F.isNotPresent(comp)) {
          return IExpr.COMPARE_TERNARY.UNDECIDABLE;
        }
        return comp >= 0 ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
      } else if (a0 instanceof IDataExpr && a1 instanceof IDataExpr) {
        IExpr comp =
            DateTimeFunctions.compareDatePeriods(a0, a1, S.GreaterEqual, EvalEngine.get());
        if (comp.isPresent()) {
          return comp.toIntDefault() >= 0 ? IExpr.COMPARE_TERNARY.TRUE
          // CPD-ON
              : IExpr.COMPARE_TERNARY.FALSE;
        }
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      return super.compareTernary(a0, a1);
    }

    @Override
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalTernary(final IExpr lower0,
        final IExpr upper0, final IExpr lower1, final IExpr upper1) {
      return inclusiveIntervalTernary(lower0, upper0, lower1, upper1);
    }

    @Override
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalDataTernary(Bounds b0, Bounds b1) {
      return inclusiveIntervalDataTernary(b0, b1);
    }
  }

  private static final class Implies extends AbstractCoreFunctionEvaluator
      implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      boolean evaled = false;
      IExpr arg1 = engine.evaluateNIL(ast.arg1());
      if (arg1.isPresent()) {
        evaled = true;
      } else {
        arg1 = ast.arg1();
      }
      if (arg1.isTrue()) {
        return ast.arg2();
      }
      if (arg1.isFalse()) {
        return S.True;
      }

      IExpr arg2 = engine.evaluateNIL(ast.arg2());
      if (arg2.isPresent()) {
        evaled = true;
      } else {
        arg2 = ast.arg2();
      }
      if (arg2.isTrue()) {
        return S.True;
      }
      if (arg2.isFalse()) {
        return F.Not(arg1);
      }
      if (arg1.equals(arg2)) {
        return S.True;
      }

      if (evaled) {
        return F.Implies(arg1, arg2);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Inequality extends AbstractEvaluator implements IComparatorFunction {
    static final IBuiltInSymbol[] COMPARATOR_SYMBOLS =
        {F.Equal, F.Greater, F.GreaterEqual, F.Less, F.LessEqual, F.Unequal};

    private static final int UNKNOWN = -3;
    private static final int UNEQUAL = -2;
    private static final int LESS_OR_LESSEQUAL = -1;
    private static final int EQUAL = 2;
    private static final int GREATER_OR_GREATEREQUAL = 1;

    /**
     * The relation between <code>a</code> and <code>c</code> which <code>a rel1 b rel2 c</code>
     * implies, for two relations of the same direction or <code>Equal</code>: a strict relation
     * wins over a non-strict one, and <code>Equal</code> keeps the other relation.
     */
    private static IExpr impliedRelation(IExpr rel1, IExpr rel2) {
      if (rel1 == S.Equal) {
        return rel2;
      }
      if (rel2 == S.Equal) {
        return rel1;
      }
      if (rel2 == S.Less || rel2 == S.Greater) {
        return rel2;
      }
      return rel1;
    }

    private static int getCompSign(IExpr e) {
      if (e.isSymbol()) {
        if (e == S.Less || e == S.LessEqual) {
          return LESS_OR_LESSEQUAL;
        }
        if (e == S.Equal) {
          return EQUAL;
        }
        if (e == S.Greater || e == S.GreaterEqual) {
          return GREATER_OR_GREATEREQUAL;
        }
        if (e == S.Unequal) {
          return UNEQUAL;
        }
      }
      return UNKNOWN;
    }

    /**
     * Split a chain of at least two relations at every relation which is no comparison: each such
     * relation keeps its own <code>Inequality(a, rel, b)</code>, and the runs of comparisons between
     * them become chains of their own, which evaluate separately.
     *
     * @return the conjunction of the parts, or {@link F#NIL} if every relation is a comparison
     */
    private static @AllowNIL IExpr splitAtUnknownRelations(final IAST ast) {
      int i = 2;
      while (i < ast.size() && getCompSign(ast.get(i)) != UNKNOWN) {
        i += 2;
      }
      if (i >= ast.size()) {
        return F.NIL;
      }
      final IASTAppendable parts = F.ast(S.And);
      int start = 1;
      for (i = 2; i < ast.size(); i += 2) {
        if (getCompSign(ast.get(i)) == UNKNOWN) {
          if (i - 1 > start) {
            parts.append(ast.subList(start, i));
          }
          parts.append(F.ternaryAST3(S.Inequality, ast.get(i - 1), ast.get(i), ast.get(i + 1)));
          start = i + 1;
        }
      }
      if (start < ast.argSize()) {
        parts.append(ast.subList(start, ast.size()));
      }
      return parts.argSize() == 1 ? F.NIL : parts;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() == 2) {
        return S.True;
      }

      if (ast.size() < 4 || (ast.size() & 1) != 0) {
        // `1` called with `2` arguments; the number of arguments is expected to be an odd number
        // >= 3.
        return Errors.printMessage(S.Inequality, "ineq",
            F.list(S.Inequality, F.ZZ(ast.argSize())), engine);
      }
      if (ast.size() == 4) {
        for (IBuiltInSymbol sym : COMPARATOR_SYMBOLS) {
          if (sym.equals(ast.arg2())) {
            return F.binaryAST2(ast.arg2(), ast.arg1(), ast.arg3());
          }
        }
        return F.NIL;
      }

      if ((ast.size() & 1) != 0) {
        return F.NIL;
      }
      final IExpr split = splitAtUnknownRelations(ast);
      if (split.isPresent()) {
        return split;
      }
      int firstSign = getCompSign(ast.arg2());
      // the direction of the first relation which isn't Equal: 1 == 1 < 3 > 2 splits at >
      int direction = firstSign == EQUAL ? 0 : firstSign;

      for (int i = 4; i < ast.size(); i += 2) {
        final int thisSign = getCompSign(ast.get(i));
        if (direction == 0 && thisSign != EQUAL) {
          direction = thisSign;
        }
        if ((thisSign != EQUAL && thisSign == -direction) || thisSign == UNEQUAL
            || firstSign == UNEQUAL) {
          IASTAppendable firstIneq = F.ast(S.Inequality);
          IASTAppendable secondIneq = F.ast(S.Inequality);
          for (int j = 1; j < ast.size(); j++) {
            final IExpr arg = ast.get(j);
            if (j < i) {
              firstIneq.append(arg);
            }
            if (j > (i - 2)) {
              secondIneq.append(arg);
            }
          }
          return F.And(firstIneq, secondIneq);
        }
      }

      IASTAppendable res = F.ast(S.Inequality);
      IExpr lastOp = F.NIL;
      for (int i = 0; i < ast.argSize() / 2; i++) {
        final IExpr lhs = ast.get(2 * i + 1);
        final IExpr op = ast.get(2 * i + 2);
        final IExpr rhs = ast.get(2 * i + 3);
        // lhs compared with a later element by the relation the chain between them implies:
        // 1 == a < b gives 1 < b, not 1 == b
        IExpr implied = op;
        for (int rhsI = 2 * i + 3; rhsI < ast.size(); rhsI += 2) {
          if (rhsI > 2 * i + 3) {
            implied = impliedRelation(implied, ast.get(rhsI - 1));
          }
          final IExpr arg = engine.evaluate(F.binaryAST2(implied, lhs, ast.get(rhsI)));
          if (arg.isFalse()) {
            return S.False;
          }
        }
        IExpr evalRes = engine.evaluate(F.binaryAST2(op, lhs, rhs));
        if (!evalRes.isTrue()) {
          if (engine.evaluate(F.SameQ(lhs, res.get(res.argSize()))).isFalse()) {
            if (lastOp.isPresent() && res.size() > 2) {
              res.append(lastOp);
            }
            res.append(lhs);
          }
          res.append(op);
          res.append(rhs);
          lastOp = F.NIL;
        } else {
          lastOp = op;
        }
      }
      if (res.isEmpty()) {
        return S.True;
      }
      if (res.size() == 4) {
        return F.binaryAST2(res.arg2(), res.arg1(), res.arg3());
      }
      if (res.size() == ast.size()) {
        return F.NIL;
      }
      return res;
    }
  }

  private static final class Less extends Greater {
    @Override
    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    protected boolean isLessRelation() {
      return true;
    }

    @Override
    protected IExpr checkAssumptions(IExpr arg1, IExpr arg2) {
      if (arg2.isNegative()) {
        if (arg1.isPositiveResult()) {
          return S.False;
        }
      } else if (arg2.isPositive()) {
        if (arg1.isNegativeResult() || arg1.isZero()) {
          return S.True;
        }
      } else if (arg2.isZero()) {
        if (arg1.isNegativeResult()) {
          return S.True;
        }
        if (arg1.isPositiveResult()) {
          return S.False;
        }
      }

      IReal a2 = arg2.evalReal();
      if (a2 != null && !arg1.hasComplexNumber()) {
        if (AbstractAssumptions.assumeLessThan(arg1, arg2)) {
          return S.True;
        }
        if (AbstractAssumptions.assumeGreaterThan(arg1, arg2)) {
          return S.False;
        }
      }
      IReal a1 = arg1.evalReal();
      if (a1 != null && !arg2.hasComplexNumber()) {
        if (AbstractAssumptions.assumeGreaterThan(arg2, arg1)) {
        // CPD-ON
          return S.True;
        }
        if (AbstractAssumptions.assumeLessThan(arg2, arg1)) {
          return S.False;
        }
      }
      return compareDifference(arg2, arg1, true);
    }

    @Override
    protected IExpr simplifyCompare(IExpr a1, IExpr a2) {
      if (a1.isInfinity() && a2.isInfinity()) {
        return S.False;
      }
      if (a1.isNegativeInfinity() && a2.isNegativeInfinity()) {
        return S.False;
      }
      return simplifyCompare(a1, a2, S.Less, S.Greater, false);
    }

    @Override
    public IExpr.COMPARE_TERNARY compareTernary(final IExpr a0, final IExpr a1) {
      return super.compareTernary(a1, a0);
    }
  }

  private static final class LessEqual extends Greater {
    @Override
    protected boolean isLessRelation() {
      return true;
    }

    @Override
    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    protected boolean orEqual() {
      return true;
    }

    @Override
    protected IExpr checkAssumptions(IExpr arg1, IExpr arg2) {
      if (arg2.isNegative()) {
        if (arg1.isNonNegativeResult()) {
          return S.False;
        }
      } else if (arg2.isPositive()) {
        if (arg1.isNegativeResult() || arg1.isZero()) {
          return S.True;
        }
      } else if (arg2.isZero()) {
        if (arg1.isNegativeResult()) {
          return S.True;
        }
        if (arg1.isPositiveResult()) {
          return S.False;
        }
      }

      IReal a2 = arg2.evalReal();
      if (a2 != null && !arg1.hasComplexNumber()) {
        if (AbstractAssumptions.assumeLessEqual(arg1, arg2)) {
          return S.True;
        }
        if (AbstractAssumptions.assumeGreaterThan(arg1, arg2)) {
          return S.False;
        }
      }
      IReal a1 = arg1.evalReal();
      if (a1 != null && !arg2.hasComplexNumber()) {
        if (AbstractAssumptions.assumeGreaterThan(arg2, arg1)
        // CPD-ON
            || AbstractAssumptions.assumeGreaterEqual(arg2, arg1)) {
          return S.True;
        }
        // arg2 == arg1 still satisfies arg1 <= arg2
        if (AbstractAssumptions.assumeLessThan(arg2, arg1)) {
          return S.False;
        }
      }
      // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
      return compareDifference(arg2, arg1, false);
    }

    @Override
    protected IExpr simplifyCompare(IExpr a1, IExpr a2) {
      if (a1.isInfinity() && a2.isInfinity()) {
        return S.True;
      }
      if (a1.isNegativeInfinity() && a2.isNegativeInfinity()) {
        return S.True;
      }
      return simplifyCompare(a1, a2, S.LessEqual, S.GreaterEqual, false);
    }

    @Override
    public IExpr.COMPARE_TERNARY compareTernary(final IExpr a0, final IExpr a1) {
      IExpr[] dimensionless = org.matheclipse.core.units.QuantityOps.dimensionlessOperands(a0, a1,
          EvalEngine.get());
      if (dimensionless != null) {
        // a dimensionless quantity is ordered as the number it stands for
        return compareTernary(dimensionless[0], dimensionless[1]);
      }
      if (a0.equals(a1) && a0.isRealResult() && a1.isRealResult()) {
        return IExpr.COMPARE_TERNARY.TRUE;
      } else if (a0.isQuantity() && a1.isQuantity()) {
        int comp = quantityCompareTo((IAST) a0, (IAST) a1);
        if (F.isNotPresent(comp)) {
          return IExpr.COMPARE_TERNARY.UNDECIDABLE;
        }
        return comp <= 0 ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
      } else if (a0 instanceof IDataExpr && a1 instanceof IDataExpr) {
        IExpr comp =
            DateTimeFunctions.compareDatePeriods(a0, a1, S.LessEqual, EvalEngine.get());
        if (comp.isPresent()) {
          return comp.toIntDefault() <= 0 ? IExpr.COMPARE_TERNARY.TRUE
          // CPD-ON
              : IExpr.COMPARE_TERNARY.FALSE;
        }
        return IExpr.COMPARE_TERNARY.UNDECIDABLE;
      }
      return super.compareTernary(a1, a0);
    }

    @Override
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalTernary(final IExpr lower0,
        final IExpr upper0, final IExpr lower1, final IExpr upper1) {
      // LessEqual delegates to Greater with swapped arguments; use the inclusive bound so that
      // touching intervals (e.g. [1,2] <= [2,3]) compare as True.
      return inclusiveIntervalTernary(lower0, upper0, lower1, upper1);
    }

    @Override
    protected IExpr.COMPARE_TERNARY compareGreaterIntervalDataTernary(Bounds b0, Bounds b1) {
      // see GreaterEqual: LessEqual reaches this with swapped arguments
      return inclusiveIntervalDataTernary(b0, b1);
    }
  }

  private static class CompareOperator extends AbstractFunctionEvaluator {
    final IBuiltInSymbol operatorHead;
    final IBuiltInSymbol comparatorHead;

    public CompareOperator(IBuiltInSymbol operatorHead, IBuiltInSymbol comparatorHead) {
      this.operatorHead = operatorHead;
      this.comparatorHead = comparatorHead;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr head = ast.head();
        if (head.isAST(operatorHead, 2)) {
          return F.binaryAST2(comparatorHead, ast.arg1(), head.first());
        }
      }
      if ((comparatorHead == S.Equal || comparatorHead == S.Unequal)
          && ast.head().isAST(operatorHead, 2)) {
        // all of the arguments and the value
        IASTAppendable comparison = F.ast(comparatorHead, ast.argSize() + 1);
        comparison.appendArgs(ast);
        comparison.append(ast.head().first());
        return comparison;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return comparatorHead == S.Equal || comparatorHead == S.Unequal ? null : ARGS_0_1_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   * The arguments of a <code>Max</code> (or <code>Min</code>) with every interval replaced by its
   * largest (or smallest) value, so that intervals compare with each other and with numbers:
   * <code>Max(Interval({1,3}), Interval({2,7}))</code> is <code>7</code>.
   *
   * @param args the flattened arguments
   * @param max <code>true</code> for <code>Max</code>, <code>false</code> for <code>Min</code>
   * @return the new arguments, or {@link F#NIL} if there is no interval which could be replaced
   */
  private static @AllowNIL IASTAppendable intervalExtremes(IAST args, boolean max) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < args.size(); i++) {
      final IExpr arg = args.get(i);
      IExpr extreme = F.NIL;
      if (arg.isInterval()) {
        extreme = max ? IntervalSym.max((IAST) arg) : IntervalSym.min((IAST) arg);
      } else if (arg.isIntervalData()) {
        try {
          IAST intervalData = IntervalDataSym.normalize((IAST) arg);
          extreme = max
              ? F.eval(F.mapFunction(S.Max, intervalData, list -> ((IAST) list).arg4()))
              : F.eval(F.mapFunction(S.Min, intervalData, list -> ((IAST) list).arg1()));
        } catch (ArgumentTypeException e) {
          extreme = F.NIL;
        }
      }
      if (extreme.isPresent()) {
        if (result.isNIL()) {
          result = args.copyAppendable();
        }
        result.set(i, extreme);
      }
    }
    return result;
  }

  private static class Max extends Min {
    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    private final static ISymbol MAX_DUMMY_SYMBOL = F.Dummy("$Max");

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final IAST original = ast;
      IASTMutable copy = ast.setAtCopy(0, getDummySymbol());
      IExpr dummyEvaled = engine.evaluateNIL(copy);
      boolean evaled = false;
      if (dummyEvaled.isNIL()) {
        dummyEvaled = copy;
      } else {
        evaled = true;
      }
      if (dummyEvaled.isAST(getDummySymbol())) {
        if (dummyEvaled == copy) {
          copy.set(0, S.Max);
        } else {
          // an evaluated result may be shared: change the head of a copy
          copy = ((IAST) dummyEvaled).setAtCopy(0, S.Max);
        }
        // CPD-ON
        ast = copy;
        evaled = evaled || argumentsReordered(ast, original);
        if (ast.isAST0()) {
          return F.CNInfinity;
        }
        int allocSize = F.allocLevel1(ast, x -> x.isList());
        IASTAppendable result = F.ast(S.Max, allocSize);
        evaled = flattenListRecursive(ast, result, engine) || evaled;
        if (result.exists(IExpr::isIndeterminate)) {
          // no order for an indeterminate value
          return S.Indeterminate;
        }
        final IASTAppendable extremes = intervalExtremes(result, true);
        if (extremes.isPresent()) {
          result = extremes;
          evaled = true;
        }
        final IAST nonReal = nonRealArguments(result, engine);
        if (nonReal.isPresent()) {
          return unorderedArguments(original, ast, result, nonReal, engine);
        }
        return maximum(result, evaled, engine);
      }
      return F.NIL;
    }

    @Override
    protected ISymbol getDummySymbol() {
      return MAX_DUMMY_SYMBOL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    private static @AllowNIL IExpr maximum(IAST list, boolean flattenedList, EvalEngine engine) {
      boolean evaled = false;
      IASTAppendable f = list.remove(x -> x.isNegativeInfinity());
      if (f.isPresent()) {
        if (f.isAST0()) {
          return F.CNInfinity;
        }
        list = f;
        evaled = true;
      }
      if (!evaled) {
        evaled = flattenedList;
      }

      if (list.isEmpty()) {
        return F.CNInfinity;
      }
      IExpr max1;
      IExpr max2;
      max1 = list.arg1();

      IExpr comp;
      f = list.copyHead();
      for (int i = 2; i < list.size(); i++) {
        max2 = list.get(i);
        if (max1.equals(max2)) {
          continue;
        }
        int c = CompareUtil.orderNumeric(max1, max2, engine);
        if (c != CompareUtil.NOT_COMPARABLE) {
          if (c < 0) {
            max1 = max2;
          }
          evaled = true;
          continue;
        }
        comp = engine.evaluate(F.Greater(max1, max2));
        if (comp.isPresent() && Min.knownEqual(max1, max2, engine)) {
          // only a==b is known: keeps Max(a,b)
          comp = F.NIL;
        }
        if (comp.isFalse()) {
          max1 = max2;
          evaled = true;
        } else if (comp.isTrue()) {
          evaled = true;
        } else {
          // Greater() is undecidable for an assumption like a>=b, which still determines the
          // maximum. An assumption a==b on the other hand leaves both of them undecidable, so
          // that Max(a,b) is kept.
          comp = engine.evaluate(F.GreaterEqual(max1, max2));
          if (comp.isPresent() && Min.knownEqual(max1, max2, engine)) {
            // only a==b is known: keeps Max(a,b)
            comp = F.NIL;
          }
          if (comp.isTrue()) {
            evaled = true;
          } else if (comp.isFalse()) {
            max1 = max2;
            evaled = true;
          } else if (max1.isRealResult()) {
            f.append(max2);
          } else {
            f.append(max1);
            max1 = max2;
          }
        }
      }
      if (f.size() > 1) {
        f.append(max1);
        if (!evaled) {
          return F.NIL;
        }
        f.sortInplace();
        return f;
      } else {
        return max1;
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT,
          Attribute.NUMERICFUNCTION);
      MAX_DUMMY_SYMBOL.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT);
    }
  }

  private static class Min extends AbstractCoreFunctionEvaluator {
    // CPD-OFF mirrored comparison and Max/Min evaluators, each with its own assumption handling
    private final static ISymbol MIN_DUMMY_SYMBOL = F.Dummy("$Min");

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      final IAST original = ast;
      IASTMutable copy = ast.setAtCopy(0, getDummySymbol());
      IExpr dummyEvaled = engine.evaluateNIL(copy);
      boolean evaled = false;
      if (dummyEvaled.isNIL()) {
        dummyEvaled = copy;
      } else {
        evaled = true;
      }
      if (dummyEvaled.isAST(getDummySymbol())) {
        if (dummyEvaled == copy) {
          copy.set(0, S.Min);
        } else {
          // an evaluated result may be shared: change the head of a copy
          copy = ((IAST) dummyEvaled).setAtCopy(0, S.Min);
        }
        // CPD-ON
        ast = copy;
        evaled = evaled || argumentsReordered(ast, original);
        if (ast.isAST0()) {
          return F.CInfinity;
        }
        int allocSize = F.allocLevel1(ast, x -> x.isList());
        IASTAppendable result = F.ast(S.Min, allocSize);
        evaled = flattenListRecursive(ast, result, engine) || evaled;
        if (result.exists(IExpr::isIndeterminate)) {
          // no order for an indeterminate value
          return S.Indeterminate;
        }
        final IASTAppendable extremes = intervalExtremes(result, false);
        if (extremes.isPresent()) {
          result = extremes;
          evaled = true;
        }
        final IAST nonReal = nonRealArguments(result, engine);
        if (nonReal.isPresent()) {
          return unorderedArguments(original, ast, result, nonReal, engine);
        }
        return minimum(result, evaled, engine);
      }
      return F.NIL;
    }

    protected ISymbol getDummySymbol() {
      return MIN_DUMMY_SYMBOL;
    }

    /**
     * The arguments which have no place in the order of the real numbers, in canonical order.
     *
     * @param flattened the arguments with the lists dissolved
     * @return {@link F#NIL} if there is no such argument or nothing to compare it with
     */
    protected static IAST nonRealArguments(IAST flattened, EvalEngine engine) {
      if (flattened.argSize() < 2) {
        return F.NIL;
      }
      IASTAppendable nonReal = F.NIL;
      IExpr first = F.NIL;
      boolean different = false;
      for (int i = 1; i < flattened.size(); i++) {
        final IExpr x = flattened.get(i);
        // the neutral element -Infinity (Infinity for Min) is a value to compare with too
        if (first.isNIL()) {
          first = x;
        } else if (!different && !first.equals(x)) {
          different = true;
        }
        if (isNonRealValue(x, engine)) {
          if (nonReal.isNIL()) {
            nonReal = F.ListAlloc(flattened.argSize());
          }
          nonReal.append(x);
        }
      }
      if (!different) {
        // nothing to compare with
        return F.NIL;
      }
      if (nonReal.isPresent()) {
        EvalAttributes.sort(nonReal);
      }
      return nonReal;
    }

    /** <code>-Infinity</code> for <code>Max</code> and <code>Infinity</code> for <code>Min</code>. */
    private static boolean isNeutralElement(IExpr x, boolean isMax) {
      return isMax ? x.isNegativeInfinity() : x.isInfinity();
    }

    /**
     * The dummy evaluation may sort an unchanged copy in place and report no change. The call is
     * then still changed if its arguments differ from those of the original call.
     *
     * @param ast the call with evaluated, sorted arguments
     * @param original the call as it came in
     * @return <code>true</code> if the arguments of <code>ast</code> differ from the original ones
     */
    protected static boolean argumentsReordered(IAST ast, IAST original) {
      if (ast.size() != original.size()) {
        return true;
      }
      for (int i = 1; i < ast.size(); i++) {
        if (!ast.get(i).equals(original.get(i))) {
          return true;
        }
      }
      return false;
    }

    /**
     * <code>Max</code> or <code>Min</code> of arguments of which some can't be ordered. The call
     * stays, with a message for what could not be compared:
     * <ul>
     * <li>A list which holds a non-real value among other elements is compared within itself
     * first. It is named as a whole and the call stays as it is; other lists are dissolved.
     * <li><code>Max</code> names every non-real argument in canonical order, <code>Min</code> in
     * reverse order. The arguments which can be ordered are still reduced to their extreme, and the
     * shorter call is evaluated (and reported) again.
     * <li><code>Min</code> of plain arguments which has real and non-real numbers names the whole
     * call for these numbers and reduces nothing.
     * </ul>
     *
     * @param original the call as it came in
     * @param ast the call with evaluated, sorted arguments
     * @param flattened the arguments of <code>ast</code> with the lists dissolved
     * @param nonReal the arguments of <code>flattened</code> without an order, sorted
     * @return {@link F#NIL} if the call is unchanged
     */
    protected static @AllowNIL IExpr unorderedArguments(IAST original, IAST ast, IAST flattened,
        IAST nonReal, EvalEngine engine) {
      final ISymbol head = ast.topHead();
      final boolean isMax = head == S.Max;
      boolean listArgument = false;
      boolean unorderedList = false;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        if (arg.isList()) {
          listArgument = true;
          final IAST elements = (IAST) F.Flatten.of(engine, arg);
          if (elements.argSize() >= 2 && elements.exists(x -> isNonRealValue(x, engine))) {
            // Invalid comparison with `1` attempted.
            Errors.printMessage(head, "nord", F.list(arg), engine);
            unorderedList = true;
          }
        }
      }
      if (unorderedList) {
        return ast.equals(original) ? F.NIL : ast;
      }

      final boolean wholeCall = !isMax && !listArgument && flattened.exists(x -> x.isReal())
          && nonReal.exists(x -> x.isNumber());
      boolean complexInfinity = false;
      for (int i = 1; i < nonReal.size(); i++) {
        final IExpr x = nonReal.get(isMax ? i : nonReal.size() - i);
        if (wholeCall && x.isNumber()) {
          continue;
        }
        if (x.isComplexInfinity()) {
          if (complexInfinity) {
            continue;
          }
          complexInfinity = true;
        }
        Errors.printMessage(head, "nord", F.list(x), engine);
      }
      if (wholeCall) {
        final IASTMutable call = flattened.copy();
        EvalAttributes.sort(call);
        Errors.printMessage(head, "nord", F.list(call), engine);
        return call.equals(original) ? F.NIL : call;
      }

      final IASTAppendable ordered = flattened.copyHead();
      for (int i = 1; i < flattened.size(); i++) {
        final IExpr x = flattened.get(i);
        if (!isNeutralElement(x, isMax) && !nonReal.contains(x)) {
          ordered.append(x);
        }
      }
      if (ordered.isEmpty()) {
        // only the neutral element is left beside the non-real arguments: it stays
        flattened.forEach(x -> {
          if (isNeutralElement(x, isMax)) {
            ordered.append(x);
          }
        });
      }
      final IExpr extreme = ordered.argSize() < 2 ? F.NIL
          : isMax ? Max.maximum(ordered, false, engine) : minimum(ordered, false, engine);
      final IASTAppendable result = F.ast(head, flattened.argSize());
      result.appendArgs(nonReal);
      if (extreme.isNIL()) {
        result.appendArgs(ordered);
      } else if (extreme.isAST(head)) {
        result.appendArgs((IAST) extreme);
      } else {
        result.append(extreme);
      }
      EvalAttributes.sort(result);
      return result.equals(original) ? F.NIL : result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }

    protected boolean flattenListRecursive(IAST ast, IASTAppendable result, EvalEngine engine) {
      // the non-number arguments collected so far, to drop repeated ones in linear time
      java.util.Set<IExpr> seen = new java.util.HashSet<IExpr>();
      for (int i = 1; i < result.size(); i++) {
        if (!result.get(i).isNumber()) {
          seen.add(result.get(i));
        }
      }
      return flattenListRecursive(ast, result, seen, engine);
    }

    private boolean flattenListRecursive(IAST ast, IASTAppendable result, java.util.Set<IExpr> seen,
        EvalEngine engine) {
      boolean evaled = false;
      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = ast.get(i);
        if (arg.isSparseArray()) {
          // the stored values, and the background where an element isn't stored
          int before = result.size();
          appendSparseArrayValues((ISparseArray) arg, result);
          for (int j = before; j < result.size(); j++) {
            if (!result.get(j).isNumber()) {
              seen.add(result.get(j));
            }
          }
          evaled = true;
          continue;
        }
        if (arg.isNumericArray()
            || arg instanceof org.matheclipse.core.expression.data.ByteArrayExpr) {
          // the elements of a numeric array, the byte values of a byte array
          flattenListRecursive((IAST) arg.normal(false), result, seen, engine);
          evaled = true;
          continue;
        }
        if (arg.isEmptyList()) {
          if (seen.add(arg)) {
            // an empty list gives the identity: Max({},x) is Max(x,-Infinity)
            result.append(result.head() == S.Max ? F.CNInfinity : F.CInfinity);
          }
          evaled = true;
          continue;
        }
        int dim = arg.isVector();
        if (dim >= 0) {
          IExpr normal = arg.normal(false);
          if (normal.isList()) {
            flattenListRecursive((IAST) normal, result, seen, engine);
            evaled = true;
            continue;
          }
        } else if (arg.isListOrAssociation()) {
          flattenListRecursive((IAST) arg, result, seen, engine);
          evaled = true;
          continue;
        }
        if (arg.isAST(result.head()) && arg.argSize() > 0) {
          // Max(Max(a,b),c) is Max(a,b,c): the evaluation under the dummy head doesn't flatten it
          flattenListRecursive((IAST) arg, result, seen, engine);
          evaled = true;
          continue;
        }
        if (!arg.isNumber() && !seen.add(arg)) {
          // Max(a,a) is Max(a); numbers are compared anyway
          evaled = true;
          continue;
        }
        result.append(arg);
      }
      return evaled;
    }

    private static void appendSparseArrayValues(ISparseArray sparseArray,
        IASTAppendable result) {
      final IExpr background = sparseArray.getDefaultValue();
      int stored = 0;
      for (TrieNode<int[], IExpr> entry : ((SparseArrayExpr) sparseArray).toData().nodeSet()) {
        if (!entry.getValue().equals(background)) {
          result.append(entry.getValue());
          stored++;
        }
      }
      double size = 1.0;
      for (int d : sparseArray.getDimension()) {
        size *= d;
      }
      if (stored < size) {
        result.append(background);
      }
    }

    /**
     * Whether the assumptions only say <code>a==b</code> (recorded as <code>a-b==0</code>), which
     * Doesn't use to decide <code>Min(a,b)</code> or <code>Max(a,b)</code>:
     * <code>Refine(Max(a,b), a==b)</code> stays <code>Max(a,b)</code>.
     */
    static boolean knownEqual(IExpr a, IExpr b, EvalEngine engine) {
      IAssumptions assumptions = engine.getAssumptions();
      if (assumptions == null || a.isNumber() || b.isNumber()) {
        return false;
      }
      IAST zeros = assumptions.zeroPolynomials();
      if (zeros == null || zeros.isEmpty()) {
        return false;
      }
      IExpr difference = engine.evaluate(F.Subtract(a, b));
      IExpr negated = engine.evaluate(F.Negate(difference));
      return zeros.exists(z -> z.equals(difference) || z.equals(negated));
    }

    private static @AllowNIL IExpr minimum(IAST list, final boolean flattenedList, EvalEngine engine) {
      boolean evaled = false;
      IASTAppendable f = list.remove(x -> x.isInfinity());
      if (f.isPresent()) {
        if (f.isAST0()) {
          // all the arguments are Infinity
          return F.CInfinity;
        }
        list = f;
        evaled = true;
      }
      if (!evaled) {
        evaled = flattenedList;
      }

      if (list.isEmpty()) {
        return F.CInfinity;
      }
      IExpr min1;
      IExpr min2;
      min1 = list.arg1();
      f = list.copyHead();

      IExpr comp;
      for (int i = 2; i < list.size(); i++) {
        min2 = list.get(i);
        if (min2.isInfinity()) {
          evaled = true;
          continue;
        }

        if (min1.equals(min2)) {
          continue;
        }
        int c = CompareUtil.orderNumeric(min1, min2, engine);
        if (c != CompareUtil.NOT_COMPARABLE) {
          // A number and an exact expression of the same value, Min returns the
          // expression and Max the number
          if (c > 0 || (c == 0 && min1.isNumber() && !min2.isNumber())) {
            min1 = min2;
          }
          evaled = true;
          continue;
        }
        comp = engine.evaluate(F.Less(min1, min2));
        if (comp.isPresent() && knownEqual(min1, min2, engine)) {
          // only a==b is known: keeps Min(a,b)
          comp = F.NIL;
        }
        if (comp.isFalse()) {
          min1 = min2;
          evaled = true;
        } else if (comp.isTrue()) {
          evaled = true;
        } else {
          // Less() is undecidable for an assumption like a<=b, which still determines the
          // minimum. An assumption a==b on the other hand leaves both of them undecidable, so
          // that Min(a,b) is kept.
          comp = engine.evaluate(F.LessEqual(min1, min2));
          if (comp.isPresent() && knownEqual(min1, min2, engine)) {
            // only a==b is known: keeps Min(a,b)
            comp = F.NIL;
          }
          if (comp.isTrue()) {
            evaled = true;
          } else if (comp.isFalse()) {
            min1 = min2;
            evaled = true;
          } else if (min1.isRealResult()) {
            f.append(min2);
          } else {
            f.append(min1);
            min1 = min2;
          }
        }
      }
      if (f.size() > 1) {
        f.append(1, min1);
        if (!evaled) {
          return F.NIL;
        }
        f.sortInplace();
        return f;
      } else {
        return min1;
      }
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT,
          Attribute.NUMERICFUNCTION);
      MIN_DUMMY_SYMBOL.setAttributes(Attribute.ONEIDENTITY, Attribute.ORDERLESS, Attribute.FLAT);

    }
  }

  private static class MinMax extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST1()) {
        if (arg1.isList() || arg1.isAssociation() || arg1.isSparseArray() || arg1.isInterval()
            || arg1.isIntervalData()) {
          if ((arg1.isInterval() || arg1.isIntervalData()) && !isRealValuedInterval(arg1)) {
            // symbolic interval endpoints are not orderable -> leave MinMax unevaluated
            return F.NIL;
          }
          return F.list(F.Min(arg1), F.Max(arg1));
        }
      } else if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg1.isList() || arg1.isAssociation() || arg1.isSparseArray() || arg1.isInterval()
            || arg1.isIntervalData()) {
          if ((arg1.isInterval() || arg1.isIntervalData()) && !isRealValuedInterval(arg1)) {
            return F.NIL;
          }
          if (arg2.isList()) {
            if (arg2.size() == 3 && arg2.first().isNumericFunction(true)
                && arg2.second().isNumericFunction(true)) {
              return F.list(F.Subtract(F.Min(arg1), arg2.first()),
                  F.Plus(F.Max(arg1), arg2.second()));
            }
          } else if (arg2.isNumericFunction(true)) {
            return F.list(F.Subtract(F.Min(arg1), arg2), F.Plus(F.Max(arg1), arg2));
          } else if (arg2.isAST(S.Scaled, 2) && arg2.first().isNumericFunction(true)) {
            IExpr delta =
                engine.evaluate(F.Times(arg2.first(), F.Subtract(F.Max(arg1), F.Min(arg1))));
            return F.list(F.Subtract(F.Min(arg1), delta), F.Plus(F.Max(arg1), delta));
          }
        }
      }

      return F.NIL;
    }

    /**
     * Test whether every endpoint of an <code>Interval</code> or <code>IntervalData</code> is a
     * real-valued (or infinite) bound, so that <code>Min</code> and <code>Max</code> can order
     * them. Returns <code>false</code> for symbolic endpoints like <code>Interval({a,b})</code>.
     */
    private static boolean isRealValuedInterval(IExpr interval) {
      IAST ast = (IAST) interval;
      for (int i = 1; i < ast.size(); i++) {
        IExpr sub = ast.get(i);
        if (!sub.isList() || ((IAST) sub).size() < 3) {
          return false;
        }
        IAST subList = (IAST) sub;
        IExpr lo = subList.arg1();
        IExpr hi = subList.last();
        if (!isOrderableBound(lo) || !isOrderableBound(hi)) {
          return false;
        }
      }
      return true;
    }

    private static boolean isOrderableBound(IExpr bound) {
      return bound.isRealResult() || bound.isInfinity() || bound.isNegativeInfinity();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class Nand extends AbstractCoreFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      if (ast.isAST0()) {
        return S.False;
      // CPD-OFF mirrored logic and comparison evaluators
      }
      if (ast.isAST1()) {
        return F.Not(ast.arg1());
      }
      IASTAppendable result = ast.copyHead();
      boolean evaled = false;

      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = engine.evaluate(ast.get(i));
        if (arg.isFalse()) {
        // CPD-ON
          return S.True;
        } else if (arg.isTrue()) {
          evaled = true;
        } else {
          result.append(arg);
        }
      }
      if (evaled) {
        if (result.isAST0()) {
          return S.False;
        }
        if (result.isAST1()) {
          return F.Not(result.arg1());
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   * The sign of an exact real numeric argument of <code>Positive, Negative, NonNegative</code> or
   * <code>NonPositive</code>, decided as <code>Sign</code> decides it, so that a difference of
   * nearly equal numbers is not taken for its machine value: <code>Pi-314159265358979323846/10^20
   * </code> is positive.
   *
   * @return <code>-1, 0, 1</code>, {@link CompareUtil#NOT_COMPARABLE} for any other argument, or
   *         {@link CompareUtil#UNCERTAIN} after the message <code>N::meprec</code>, if the sign
   *         can't be told
   */
  private static int exactArgumentSign(final IExpr arg1, EvalEngine engine) {
    if (!arg1.isAST() || !arg1.isNumericFunction(true)
        || !arg1.isFree(x -> x.isInexactNumber(), false)) {
      return CompareUtil.NOT_COMPARABLE;
    }
    final int sign = CompareUtil.numericSign(arg1, engine);
    if (sign == CompareUtil.UNCERTAIN) {
      CompareUtil.printSignUncertain(arg1, engine);
    }
    return sign;
  }

  /** The digits with which {@link #isNonRealNumeric(IExpr, EvalEngine)} calculates a value. */
  private static final long NON_REAL_DIGITS = 30L;

  /**
   * Test if a numeric expression which is no number has a value which isn't real, as
   * <code>ArcSin(2)</code> or <code>(-1)^(1/3)</code>: its imaginary part is not zero within the
   * error of the calculation.
   */
  private static boolean isNonRealNumeric(final IExpr arg1, final EvalEngine engine) {
    if (arg1.isNumber() || !arg1.isNumericFunction(true)) {
      return false;
    }
    final IExpr value = engine.evalN(arg1, NON_REAL_DIGITS);
    return value instanceof INumber && !value.isReal() && !((INumber) value).im().isZero();
  }

  private static class Negative extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isQuantity()) {
        // the sign of a quantity is the sign of its magnitude
        return org.matheclipse.core.units.QuantityOps.testMagnitude((IAST) arg1, S.Negative,
            engine);
      }
      final int sign = exactArgumentSign(arg1, engine);
      if (sign != CompareUtil.NOT_COMPARABLE) {
        return sign == CompareUtil.UNCERTAIN ? F.NIL : F.booleSymbol(sign < 0);
      }
      if (arg1.isNegativeResult()) {
        return S.True;
      }
      if (arg1.isNonNegativeResult()) {
        return S.False;
      }
      if (arg1.isNumber()) {
        return S.False;
      }
      final IReal realNumber = arg1.evalReal();
      if (realNumber == null && isNonRealNumeric(arg1, engine)) {
        // a value which shows no I, as ArcSin(2), has no sign either
        return S.False;
      }
      if (realNumber != null) {
        return F.booleSymbol(realNumber.isNegative());
      }
      if (arg1.isNegativeInfinity()) {
        return S.True;
      }
      if (arg1.isInfinity()) {
        return S.False;
      }
      if (arg1.isInterval()) {
        COMPARE_TERNARY forAll = IntervalSym.forAll((IAST) arg1, x -> x.isNegativeResult(),
            x -> x.isNonNegativeResult());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      if (arg1.isIntervalData()) {
        COMPARE_TERNARY forAll = IntervalDataSym.forAll((IAST) arg1, //
            (x, closed) -> closed ? x.isNegativeResult() : (x.isNegativeResult() || x.isZero()), //
            (x, closed) -> x.isNonNegativeResult());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class NoneTrue extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = normalSparse(ast.arg1());
      if (arg1.isAST()) {
        IAST list = (IAST) arg1;
        IExpr head = ast.arg2();
        return noneTrue(list, head, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }

    public IExpr noneTrue(IAST list, IExpr head, EvalEngine engine) {
      IASTAppendable logicalNor = F.ast(S.Nor);
      if (list.exists(x -> collectUnlessTrue(x, head, logicalNor, engine))) {
        return S.False;
      }
      return logicalNor.isAST0() ? S.True : logicalNor;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class NonNegative extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isQuantity()) {
        // the sign of a quantity is the sign of its magnitude
        return org.matheclipse.core.units.QuantityOps.testMagnitude((IAST) arg1, S.NonNegative,
            engine);
      }
      final int sign = exactArgumentSign(arg1, engine);
      if (sign != CompareUtil.NOT_COMPARABLE) {
        return sign == CompareUtil.UNCERTAIN ? F.NIL : F.booleSymbol(sign >= 0);
      }
      if (arg1.isNonNegativeResult()) {
        return S.True;
      }
      if (arg1.isNegativeResult()) {
        return S.False;
      }
      if (arg1.isNumber()) {
        return S.False;
      }
      final IReal realNumber = arg1.evalReal();
      if (realNumber == null && isNonRealNumeric(arg1, engine)) {
        // a value which shows no I, as ArcSin(2), has no sign either
        return S.False;
      }
      if (realNumber != null) {
        return F.booleSymbol(!realNumber.isNegative());
      }
      if (arg1.isNegativeInfinity()) {
        return S.False;
      }
      if (arg1.isInfinity()) {
        return S.True;
      }
      if (arg1.isInterval()) {
        COMPARE_TERNARY forAll = IntervalSym.forAll((IAST) arg1, x -> x.isNonNegativeResult(),
            x -> x.isNegativeResult() || x.isZero());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      if (arg1.isIntervalData()) {
        COMPARE_TERNARY forAll = IntervalDataSym.forAll((IAST) arg1, //
            (x, closed) -> x.isNonNegativeResult(), //
            (x, closed) -> closed ? x.isNegativeResult() : (x.isNegativeResult() || x.isZero()));
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static final class NonPositive extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isQuantity()) {
        // the sign of a quantity is the sign of its magnitude
        return org.matheclipse.core.units.QuantityOps.testMagnitude((IAST) arg1, S.NonPositive,
            engine);
      }
      if (arg1.isReal()) {
        // a number by its sign: isZero() takes a small machine number like 3.*^-20 for zero
        return F.booleSymbol(!((IReal) arg1).isPositive());
      }
      final int sign = exactArgumentSign(arg1, engine);
      if (sign != CompareUtil.NOT_COMPARABLE) {
        return sign == CompareUtil.UNCERTAIN ? F.NIL : F.booleSymbol(sign <= 0);
      }
      if (arg1.isNegativeResult() || arg1.isZero() || arg1.isNonPositiveResult()) {
        return S.True;
      }
      if (arg1.isPositiveResult()) {
        return S.False;
      }
      if (arg1.isNumber()) {
        return S.False;
      }
      final IReal realNumber = arg1.evalReal();
      if (realNumber == null && isNonRealNumeric(arg1, engine)) {
        // a value which shows no I, as ArcSin(2), has no sign either
        return S.False;
      }
      if (realNumber != null) {
        return F.booleSymbol(!realNumber.isPositive());
      }
      if (arg1.isInterval()) {
        COMPARE_TERNARY forAll = IntervalSym.forAll((IAST) arg1,
            x -> x.isNegativeResult() || x.isZero(), x -> x.isNonNegativeResult());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      if (arg1.isIntervalData()) {
        COMPARE_TERNARY forAll = IntervalDataSym.forAll((IAST) arg1, //
            (x, closed) -> x.isNegativeResult() || x.isZero(), //
            (x, closed) -> closed ? x.isPositiveResult() : x.isNonNegativeResult());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  private static class Nor extends AbstractCoreFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      if (ast.isAST0()) {
        return S.True;
      // CPD-OFF mirrored logic and comparison evaluators
      }
      if (ast.isAST1()) {
        return F.Not(ast.arg1());
      }
      IASTAppendable result = ast.copyHead();
      boolean evaled = false;

      for (int i = 1; i < ast.size(); i++) {
        final IExpr arg = engine.evaluate(ast.get(i));
        if (arg.isTrue()) {
        // CPD-ON
          return S.False;
        } else if (arg.isFalse()) {
          evaled = true;
        } else {
          result.append(arg);
        }
      }
      if (evaled) {
        if (result.isAST0()) {
          return S.True;
        }
        if (result.isAST1()) {
          return F.Not(result.arg1());
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static class Not extends AbstractArg1 implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr e1ObjArg(final IExpr o) {
      if (o.isTrue()) {
        return S.False;
      }
      if (o.isFalse()) {
        return S.True;
      }
      if (o.isUndefined()) {
        return S.Undefined;
      }
      if (o.isAST()) {
        IAST temp = (IAST) o;
        if (o.isNot()) {
          return o.first();
        }
        if (temp.isAST2()) {
          int functionID = temp.headID();
          if (functionID > ID.UNKNOWN) {
            switch (functionID) {
              case ID.Exists:
                return F.ForAll(temp.first(), F.Not(temp.second()));
              case ID.ForAll:
                return F.Exists(temp.first(), F.Not(temp.second()));
              case ID.Equal:
                return temp.apply(S.Unequal);
              case ID.Unequal:
                return temp.apply(S.Equal);
              case ID.Greater:
                return temp.apply(S.LessEqual);
              case ID.GreaterEqual:
                return temp.apply(S.Less);
              case ID.Less:
                return temp.apply(S.GreaterEqual);
              case ID.LessEqual:
                return temp.apply(S.Greater);
              case ID.Element:
                return temp.apply(S.NotElement);
              case ID.NotElement:
                return temp.apply(S.Element);
              default:
                break;
            }
          }
        }
      }
      return F.NIL;
    }
  }

  private static class Or extends AbstractCoreFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      if (ast.isAST0()) {
        return S.False;
      }

      boolean evaled = false;
      IAST flattenedAST = EvalAttributes.flattenDeep(ast);
      if (flattenedAST.isPresent()) {
        evaled = true;
      } else {
        flattenedAST = ast;
      }

      IASTAppendable result = flattenedAST.copyAppendable();
      int index = 1;

      for (int i = 1; i < flattenedAST.size(); i++) {
        IExpr arg = flattenedAST.get(i);
        if (arg.isUndefined()) {
          return S.Undefined;
        }
        if (arg.isTrue()) {
          if (flattenedAST.exists(x -> x.isUndefined(), i + 1)) {
            return S.Undefined;
          }
          return S.True;
        }
        if (arg.isFalse()) {
          result.remove(index);
          evaled = true;
          continue;
        }

        arg = engine.evaluateNIL(arg);
        if (arg.isPresent()) {
          if (arg.isTrue()) {
            if (flattenedAST.exists(x -> x.isUndefined(), i + 1)) {
              return S.Undefined;
            }
            return S.True;
          }
          if (arg.isFalse()) {
            result.remove(index);
            evaled = true;
            continue;
          }
          result.set(index, arg);
          evaled = true;
        } else {
          arg = flattenedAST.get(i);
        }
        index++;
      }
      if (result.isAST1()) {
        return result.arg1();
      }
      if (evaled) {
        if (result.isAST0()) {
          return S.False;
        }
        return result;
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL, Attribute.ONEIDENTITY, Attribute.FLAT);
    }
  }

  private static final class Positive extends AbstractEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isQuantity()) {
        // the sign of a quantity is the sign of its magnitude
        return org.matheclipse.core.units.QuantityOps.testMagnitude((IAST) arg1, S.Positive,
            engine);
      }
      final int sign = exactArgumentSign(arg1, engine);
      if (sign != CompareUtil.NOT_COMPARABLE) {
        return sign == CompareUtil.UNCERTAIN ? F.NIL : F.booleSymbol(sign > 0);
      }
      if (arg1.isPositiveResult()) {
        return S.True;
      }
      if (arg1.isNonPositiveResult()) {
        return S.False;
      }
      if (arg1.isNumber()) {
        return S.False;
      }
      final IReal realNumber = arg1.evalReal();
      if (realNumber == null && isNonRealNumeric(arg1, engine)) {
        // a value which shows no I, as ArcSin(2), has no sign either
        return S.False;
      }
      if (realNumber != null) {
        return F.booleSymbol(realNumber.isPositive());
      }
      if (arg1.isNegativeInfinity()) {
        return S.False;
      }
      if (arg1.isInfinity()) {
        return S.True;
      }
      if (arg1.isInterval()) {
        COMPARE_TERNARY forAll = IntervalSym.forAll((IAST) arg1, x -> x.isPositiveResult(),
            x -> x.isNegativeResult() || x.isZero());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      if (arg1.isIntervalData()) {
        COMPARE_TERNARY forAll = IntervalDataSym.forAll((IAST) arg1, //
            (x, closed) -> closed ? x.isPositiveResult() : x.isNonNegativeResult(), //
            (x, closed) -> x.isNegativeResult() || x.isZero());
        IExpr result = IExpr.convertToExpr(forAll);
        if (result.isPresent()) {
          return result;
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  // CPD-OFF mirrored logic and comparison evaluators
  private static final class SameQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IComparatorFunction, IEvaluatedArguments {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() > 2) {
        IAST temp = engine.evalArgs(ast, ISymbol.NOATTRIBUTE, false).orElse(ast);
        if (temp.isAST2()) {
          return Predicates.isSameQ(temp.arg1(), temp.arg2()) ? S.True : S.False;
          // CPD-ON
        }
        if (temp.existsLeft((x, y) -> !Predicates.isSameQ(x, y))) {
          return S.False;
        }
      }
      return S.True;
    }
  }

  private static final class SatisfiabilityCount extends AbstractFunctionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST userDefinedVariables;
      IExpr arg1 = ast.arg1();

      String method = "SAT";
      if (ast.size() > 2) {
        userDefinedVariables = ast.arg2().makeList();
        if (ast.size() > 3) {
          final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
          IExpr optionMethod = options.getOption(S.Method);
          if (optionMethod.isString()) {
            method = optionMethod.toString();
          }
        }
      } else {
        IAST pureFunction = pureBooleanFunction(arg1);
        if (pureFunction.isPresent()) {
          return logicNGSatisfiabilityCount(pureFunction.arg1(), (IAST) pureFunction.arg2());
        }
        VariablesSet vSet = new VariablesSet(arg1);
        userDefinedVariables = vSet.getVarList();
      }
      return logicNGSatisfiabilityCount(arg1, userDefinedVariables);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    private static IInteger logicNGSatisfiabilityCount(IExpr booleanExpression, IAST variables) {
      LogicFormula lf = new LogicFormula();
      final Formula formula = lf.expr2LogicNGFormula(booleanExpression, true);
      final SATSolver miniSat = MiniSat.miniSat(lf.getFactory());
      miniSat.add(formula);
      Variable[] vars = lf.ast2Variable(variables);
      // The solver enumerates only its own variables, each other one doubles the count. The formula
      // can have more variables: in (a||b||!a)&&c the first clause is always true and not added.
      SortedSet<Variable> occurring = miniSat.knownVariables();
      List<Variable> inFormula = new ArrayList<>(vars.length);
      int absent = 0;
      for (Variable v : new LinkedHashSet<>(Arrays.asList(vars))) {
        if (occurring.contains(v)) {
          inFormula.add(v);
        } else {
          absent++;
        }
      }
      List<Assignment> assignments =
          miniSat.enumerateAllModels(inFormula.toArray(new Variable[inFormula.size()]));
      return F.ZZ(BigInteger.valueOf(assignments.size()).shiftLeft(absent));
    }
  }

  /**
   * The body of the pure function <code>f</code>, with a new variable for each of its parameters
   * or slots, and the list of these variables.
   *
   * @return <code>{body, {v1, v2, ...}}</code> or {@link F#NIL} if <code>f</code> is no pure
   *         function
   */
  private static IAST pureBooleanFunction(IExpr f) {
    if (!f.isAST(S.Function) || f.argSize() < 1 || f.argSize() > 2) {
      return F.NIL;
    }
    IAST function = (IAST) f;
    if (function.argSize() == 1) {
      IExpr body = function.arg1();
      int n = 0;
      while (n < Config.MAX_BOOLEAN_COUNTING_FUNCTION_VARIABLES && !body.isFree(F.Slot(n + 1))) {
        n++;
      }
      if (!body.isFree(F.Slot(n + 1)) || !body.isFree(x -> x.isAST(S.SlotSequence), true)) {
        return F.NIL;
      }
      final int slots = n;
      IASTAppendable variables = F.ListAlloc(slots);
      for (int i = 1; i <= slots; i++) {
        variables.append(F.Dummy("slot" + i));
      }
      IExpr formula = body.replaceAll(x -> {
        if (x.isSlot()) {
          int k = x.first().toIntDefault();
          if (k >= 1 && k <= slots) {
            return variables.get(k);
          }
        }
        return F.NIL;
      }).orElse(body);
      return F.list(formula, variables);
    }
    IAST parameters = function.arg1().makeList();
    if (!parameters.forAll(x -> x.isSymbol())) {
      return F.NIL;
    }
    IASTAppendable variables = F.ListAlloc(parameters.argSize());
    IASTAppendable rules = F.ListAlloc(parameters.argSize());
    for (int i = 1; i < parameters.size(); i++) {
      ISymbol variable = F.Dummy(((ISymbol) parameters.get(i)).getSymbolName());
      variables.append(variable);
      rules.append(F.Rule(parameters.get(i), variable));
    }
    return F.list(F.subst(function.arg2(), rules), variables);
  }

  private static final class SatisfiabilityInstances extends AbstractFunctionEvaluator {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST userDefinedVariables = F.NIL;
      IExpr arg1 = ast.arg1();

      VariablesSet vSet = new VariablesSet(arg1);
      IAST variablesInFormula = vSet.getVarList();
      String method = "SAT";
      int maxChoices = 1;
      int argSize = ast.argSize();
      if (argSize > 1) {
        IExpr argN = ast.last();
        if (!argN.isRule()) {
          if (argN == S.All) {
            maxChoices = Integer.MAX_VALUE;
            argSize--;
          } else if (argN.isNumber()) {
            maxChoices = Validate.checkPositiveIntType(ast, argSize);
            argSize--;
          }
        }
        if (argSize > 2 && !ast.get(3).isRule() && !ast.get(3).isListOfRules()) {
          // the third argument is a number of instances, All or an option
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 3, engine);
        }
        if (argSize > 1) {
          userDefinedVariables = ast.arg2().makeList();
          if (argSize > 2) {
            final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
            if (options.isUnknownOption()) {
              return F.NIL;
            }
            IExpr optionMethod = options.getOption(S.Method);
            if (optionMethod.isString()) {
              method = optionMethod.toString();
            }
          }
        }
      }
      if (userDefinedVariables.isNIL()) {
        IAST pureFunction = pureBooleanFunction(arg1);
        if (pureFunction.isPresent()) {
          arg1 = pureFunction.arg1();
          userDefinedVariables = (IAST) pureFunction.arg2();
        } else if (arg1.isAST() && arg1.head().isSymbol()
            && ((ISymbol) arg1.head()).hasNumericFunctionAttribute()) {
          // `1` is not a boolean-valued pure function.
          return Errors.printMessage(S.SatisfiabilityInstances, "bfun", F.List(arg1), engine);
        } else {
          userDefinedVariables = variablesInFormula;
        }
      }
      // a formula with variables outside of the variable list stays unevaluated
      arg1 = booleanEquationsToFormula(arg1, userDefinedVariables);
      if (arg1.isNIL()) {
        return F.NIL;
      }
      return satisfiabilityInstances(arg1, userDefinedVariables, maxChoices);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Method, S.Automatic)));
    }
  }

  /**
   * Try the assignments of the variables, from <code>True</code> for all of them on and the last
   * one changing fastest, until <code>formula</code> is <code>True</code>.
   *
   * @param head the function which owns the messages
   * @return <code>False</code> if there is no such assignment; {@link F#NIL} after a message if an
   *         assignment tried before gives neither <code>True</code> nor <code>False</code>
   */
  private static @AllowNIL IExpr satisfiableQ(IBuiltInSymbol head, IExpr formula, IAST variables,
      EvalEngine engine) {
    final int n = variables.argSize();
    for (IExpr v : variables) {
      if (v.isBuiltInSymbol()) {
        // Cannot assign to raw object `1`.
        return Errors.printMessage(head, "setraw", F.List(v), engine);
      }
    }
    final boolean[] isFalse = new boolean[n + 1];
    while (true) {
      engine.checkTimeLimit();
      final IAST values = F.mapRange(1, n + 1, i -> F.booleSymbol(!isFalse[i]));
      final IExpr value = engine.evaluate(F.subst(formula, x -> {
        final int i = variables.indexOf(x);
        return i > 0 ? values.get(i) : F.NIL;
      }));
      if (value.isTrue()) {
        return S.True;
      }
      if (!value.isFalse()) {
        // `1` is not Boolean valued at `2`.
        return Errors.printMessage(head, "boolv", F.List(formula, values), engine);
      }
      int i = n;
      while (i > 0 && isFalse[i]) {
        isFalse[i--] = false;
      }
      if (i == 0) {
        return S.False;
      }
      isFalse[i] = true;
    }
  }

  private static final class SatisfiableQ extends AbstractFunctionEvaluator implements IPredicate {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTMutable userDefinedVariables;
      IExpr arg1 = ast.arg1();

      try {
        String method = "SAT";
        if (ast.size() > 2) {
          if (ast.arg2().isList()) {
            userDefinedVariables = ((IAST) ast.arg2()).copy();
            EvalAttributes.sort(userDefinedVariables);
          } else {
            userDefinedVariables = F.ListAlloc(ast.arg2());
          }
          if (ast.size() > 3) {
            final OptionArgs options = new OptionArgs(ast.topHead(), ast, 3, engine);
            if (options.isUnknownOption()) {
              return F.NIL;
            }
            IExpr optionMethod = options.getOption(S.Method);
            if (optionMethod.isString()) {
              method = optionMethod.toString();
            }
          }
          VariablesSet vSet = new VariablesSet(arg1);
          IAST variables = vSet.getVarList();
          if (variables.equals(userDefinedVariables)) {
            return logicNGSatisfiableQ(arg1);
          }

        } else {
          IAST pureFunction = pureBooleanFunction(arg1);
          return logicNGSatisfiableQ(pureFunction.isPresent() ? pureFunction.arg1() : arg1);
        }
        return satisfiableQ(S.SatisfiableQ, arg1, ast.arg2().makeList(), engine);
      } catch (MathException me) {
        return Errors.printMessage(S.SatisfiableQ, me, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, F.list(F.Rule(S.Method, S.Automatic)));
    }

    /**
     * A comparison and its negation as one atom: <code>a&gt;b</code> is <code>b&lt;a</code>,
     * <code>a&lt;=b</code> is <code>!(b&lt;a)</code> and <code>a!=b</code> is
     * <code>!(a==b)</code>.
     *
     * @return {@link F#NIL} for other expressions
     */
    private static @AllowNIL IExpr comparisonAtom(IExpr expr) {
      if (!expr.isAST2()) {
        return F.NIL;
      }
      final IExpr a = expr.first();
      final IExpr b = expr.second();
      return switch (((IAST) expr).headID()) {
        case ID.Greater -> F.Less(b, a);
        case ID.LessEqual -> F.Not(F.Less(b, a));
        case ID.GreaterEqual -> F.Not(F.Less(a, b));
        case ID.Unequal -> F.Not(a.compareTo(b) <= 0 ? F.Equal(a, b) : F.Equal(b, a));
        case ID.Equal -> a.compareTo(b) <= 0 ? F.NIL : F.Equal(b, a);
        default -> F.NIL;
      };
    }

    private static @AllowNIL IExpr logicNGSatisfiableQ(IExpr arg1) {
      LogicFormula lf = new LogicFormula();
      final Formula formula =
          lf.expr2LogicNGFormula(F.subst(arg1, SatisfiableQ::comparisonAtom), true);
      final SATSolver miniSat = MiniSat.miniSat(lf.getFactory());
      miniSat.add(formula);
      final Tristate result = miniSat.sat();
      if (result == Tristate.TRUE) {
        return S.True;
      }
      if (result == Tristate.FALSE) {
        return S.False;
      }
      return F.NIL;
    }

  }

  private static class TautologyQ extends AbstractFunctionEvaluator implements IPredicate {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IASTMutable userDefinedVariables;
      IExpr arg1 = ast.arg1();

      try {
        if (ast.isAST2()) {
          if (ast.arg2().isList()) {
            userDefinedVariables = ((IAST) ast.arg2()).copy();
            EvalAttributes.sort(userDefinedVariables);
          } else {
            userDefinedVariables = F.ListAlloc(ast.arg2());
          }
          for (IExpr v : userDefinedVariables) {
            if (v.isTrue() || v.isFalse() || v.isNumber() || v.isString()) {
              // `1` is not a valid Boolean variable.
              return Errors.printMessage(S.TautologyQ, "bvar", F.list(v), engine);
            }
          }
          if (hasNonBooleanLeaf(arg1)) {
            // `1` is not Boolean valued at `2`.
            return Errors.printMessage(S.TautologyQ, "boolv",
                F.list(F.Not(arg1), userDefinedVariables.map(x -> S.True)), engine);
          }
          VariablesSet vSet = new VariablesSet(arg1);
          IAST variables = vSet.getVarList();
          if (variables.equals(userDefinedVariables)) {
            return logicNGTautologyQ(arg1);
          }
        } else {
          IAST pureFunction = pureBooleanFunction(arg1);
          return logicNGTautologyQ(pureFunction.isPresent() ? pureFunction.arg1() : arg1);
        }

        final IExpr negated = satisfiableQ(S.TautologyQ, F.Not(arg1), ast.arg2().makeList(), engine);
        return negated.isPresent() ? F.booleSymbol(negated.isFalse()) : F.NIL;
      } catch (MathException me) {
        return Errors.printMessage(S.TautologyQ, me, engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /** Is a number or a string an operand of the connectives of <code>formula</code>? */
    private static boolean hasNonBooleanLeaf(IExpr formula) {
      if (formula.isAnd() || formula.isOr() || formula.isNot()) {
        return ((IAST) formula).exists(x -> hasNonBooleanLeaf(x));
      }
      return formula.isNumber() || formula.isString();
    }

    private static @AllowNIL IExpr logicNGTautologyQ(IExpr arg1) {
      IExpr temp = SatisfiableQ.logicNGSatisfiableQ(F.Not(arg1));
      if (temp.isPresent()) {
        return temp.isTrue() ? S.False : S.True;
      }
      return F.NIL;
    }

  }

  private static class TrueQ extends AbstractFunctionEvaluator implements IPredicate {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.equalsAt(1, S.True));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  private static final class Unequal extends Equal {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr special = undefinedOrSparse(ast, engine);
      if (special.isPresent() || isSparseComparison(ast)) {
        return special;
      }
      if (ast.size() > 2) {
        IExpr.COMPARE_TERNARY b = IExpr.COMPARE_TERNARY.UNDECIDABLE;
        if (ast.isAST2()) {
          return unequalNIL(ast.arg1(), ast.arg2(), engine);
        }

        IASTMutable result = ast.copy();
        result.setArgs(result.size(), i -> F.expandAll(result.get(i), true, true));
        // leave Unequal unevaluated at the first undecided pair: a != b != a
        int i = 2;
        int j;
        while (i < result.size()) {
          j = i;
          while (j < result.size()) {
            b = result.get(i - 1).equalTernary(result.get(j++), engine);
            if (b == IExpr.COMPARE_TERNARY.TRUE) {
              return S.False;
            } else if (b == IExpr.COMPARE_TERNARY.UNDECIDABLE) {
              return F.NIL;
            }
          }
          i++;
        }
      }
      return S.True;
    }
  }

  // CPD-OFF mirrored logic and comparison evaluators
  private static final class UnsameQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IComparatorFunction, IEvaluatedArguments {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() > 2) {
        IAST temp = engine.evalArgs(ast, ISymbol.NOATTRIBUTE, false).orElse(ast);
        if (temp.isAST2()) {
          return Predicates.isSameQ(temp.arg1(), temp.arg2()) ? S.False : S.True;
          // CPD-ON
        }
        int i = 2;
        int j;
        while (i < temp.size()) {
          j = i;
          while (j < temp.size()) {
            if (Predicates.isSameQ(temp.get(i - 1), temp.get(j++))) {
              return S.False;
            }
          }
          i++;
        }
      }
      return S.True;
    }
  }

  /**
   * Reduce <code>Xor(...)</code> or <code>Xnor(...)</code>: every <code>True</code> flips the
   * parity, <code>False</code> is dropped and identical adjacent arguments cancel (the functions
   * are <code>Orderless</code>).
   *
   * @param ast the <code>Xor</code> or <code>Xnor</code> function
   * @param negated <code>true</code> for <code>Xnor</code>
   * @param engine the evaluation engine
   * @return {@link F#NIL} if nothing could be reduced
   */
  private static @AllowNIL IExpr parityReduce(final IAST ast, boolean negated, EvalEngine engine) {
    if (ast.isEmpty()) {
      return negated ? S.True : S.False;
    }
    if (ast.isAST1()) {
      return negated ? S.Not.of(engine, ast.arg1()) : ast.arg1();
    }

    int size = ast.size();
    IASTAppendable reduced = F.ast(negated ? S.Xnor : S.Xor, ast.argSize());
    boolean evaled = false;
    boolean invert = false;

    IExpr last = null;
    for (int i = 1; i < size; i++) {
      final IExpr arg = ast.get(i);
      if (arg.isTrue()) {
        invert = !invert;
        evaled = true;
      } else if (arg.isFalse()) {
        evaled = true; // False does not alter the parity
      } else {
        // Cancel identical adjacent arguments (works due to ORDERLESS attribute)
        if (last != null && arg.equals(last)) {
          reduced.remove(reduced.size() - 1);
          if (reduced.size() > 1) {
            last = reduced.get(reduced.size() - 1);
          } else {
            last = null;
          }
          evaled = true;
        } else {
          reduced.append(arg);
          last = arg;
        }
      }
    }

    if (evaled) {
      IExpr result;
      if (reduced.isAST0()) {
        result = negated ? S.True : S.False;
      } else if (reduced.isAST1()) {
        result = negated ? S.Not.of(engine, reduced.arg1()) : reduced.arg1();
      } else {
        result = reduced;
      }

      if (invert) {
        return S.Not.of(engine, result);
      }
      return result;
    }
    return F.NIL;
  }

  /**
   * <code>Majority(e1, e2, ...)</code> is <code>True</code> if more than half of its arguments are
   * <code>True</code>.
   */
  private static class Majority extends AbstractFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int n = ast.argSize();
      int trueCount = 0;
      int falseCount = 0;
      for (int i = 1; i <= n; i++) {
        IExpr arg = ast.get(i);
        if (arg.isTrue()) {
          trueCount++;
        } else if (arg.isFalse()) {
          falseCount++;
        }
      }
      // more than half of the arguments are True, or they cannot be any more
      if (2 * trueCount > n) {
        return S.True;
      }
      if (2 * (n - falseCount) <= n) {
        return S.False;
      }
      // a True and a False argument cancel each other: the rest has the same majority
      final int pairs = Math.min(trueCount, falseCount);
      IAST rest = ast;
      if (pairs > 0) {
        IASTAppendable reduced = F.ast(S.Majority, n - 2 * pairs);
        int trueRemoved = 0;
        int falseRemoved = 0;
        for (int i = 1; i <= n; i++) {
          IExpr arg = ast.get(i);
          if (arg.isTrue() && trueRemoved < pairs) {
            trueRemoved++;
          } else if (arg.isFalse() && falseRemoved < pairs) {
            falseRemoved++;
          } else {
            reduced.append(arg);
          }
        }
        rest = reduced;
      }
      if (rest.argSize() == 1) {
        return rest.arg1();
      }
      if (rest.argSize() == 2) {
        // both arguments are needed
        return F.And(rest.arg1(), rest.arg2());
      }
      return rest == ast ? F.NIL : rest;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS);
    }
  }

  /**
   * The disjunction of the conjunctions of all subsets with more than half of the
   * <code>arguments</code>: the formula of <code>Majority(arguments)</code>.
   */
  private static Formula majorityFormula(Formula[] arguments, FormulaFactory factory,
      EvalEngine engine) {
    final int n = arguments.length;
    if (n == 0) {
      return factory.falsum();
    }
    final int k = n / 2 + 1;
    final List<Formula> terms = new ArrayList<Formula>();
    final int[] subset = new int[k];
    for (int i = 0; i < k; i++) {
      subset[i] = i;
    }
    while (true) {
      engine.checkTimeLimit();
      Formula[] term = new Formula[k];
      for (int i = 0; i < k; i++) {
        term[i] = arguments[subset[i]];
      }
      terms.add(factory.and(term));
      if (terms.size() > Config.MAX_AST_SIZE) {
        throw new ASTElementLimitExceeded(terms.size());
      }
      int i = k - 1;
      while (i >= 0 && subset[i] == n - k + i) {
        i--;
      }
      if (i < 0) {
        break;
      }
      subset[i]++;
      for (int j = i + 1; j < k; j++) {
        subset[j] = subset[j - 1] + 1;
      }
    }
    return factory.or(terms);
  }

  private static class Xnor extends AbstractFunctionEvaluator implements IBooleanFormula {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return parityReduce(ast, true, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS);
    }
  }

  private static class Xor extends AbstractFunctionEvaluator implements IBooleanFormula {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (isCurriedCall(ast)) {
        return F.NIL;
      }
      return parityReduce(ast, false, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.ORDERLESS, Attribute.ONEIDENTITY, Attribute.FLAT);
    }
  }


  private static @AllowNIL IExpr quantityEquals(IAST q1, IAST q2) {
    try {
      return org.matheclipse.core.units.QuantityOps.equalsExpr(q1, q2, EvalEngine.get());
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  private static int quantityCompareTo(IAST q1, IAST q2) {
    try {
      int result = org.matheclipse.core.units.QuantityOps.compare(q1, q2, EvalEngine.get());
      if (result != org.matheclipse.core.units.QuantityOps.INCOMPARABLE) {
        return result;
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return Config.INVALID_INT;
  }

  public static @AllowNIL IExpr unequalNIL(IExpr a1, IExpr a2, EvalEngine engine) {
    IExpr[] expanded = new IExpr[2];
    IExpr result = Equal.decideEqual(a1, a2, engine, expanded);
    if (result.isTrue()) {
      return S.False;
    }
    if (result.isFalse()) {
      return S.True;
    }
    // an undecided inequation keeps both sides as written
    return F.NIL;
  }

  /**
   * Test if the assumptions of the evaluation engine prove <code>arg1 != arg2</code>: an unequal
   * assumption like <code>x != c</code> or <code>x - y != 0</code>, or an interval of real values
   * which doesn't contain the value.
   *
   * @return <code>true</code> if <code>arg1 != arg2</code> is proven
   */
  static boolean checkUnequalAssumptions(IExpr arg1, IExpr arg2, EvalEngine engine) {
    IAssumptions assumptions = engine.getAssumptions();
    if (assumptions == null || !assumptions.hasRelations()) {
      return false;
    }
    if (arg2.isNumber() && assumptions.isUnequal(arg1, (INumber) arg2)) {
      return true;
    }
    if (arg1.isNumber() && assumptions.isUnequal(arg2, (INumber) arg1)) {
      return true;
    }
    IExpr difference = engine.evaluate(F.Subtract(arg1, arg2));
    return isAssumedNonZero(difference, assumptions, engine, 0);
  }

  /**
   * Test if the assumptions prove <code>expr != 0</code>. A product is non zero if all factors are
   * non zero and a power <code>b^e</code> with a numeric exponent is non zero if the base is non
   * zero.
   */
  private static boolean isAssumedNonZero(IExpr expr, IAssumptions assumptions, EvalEngine engine,
      int depth) {
    if (expr.isNumber()) {
      return !expr.isZero();
    }
    if (assumptions.isUnequal(expr, F.C0)
        || assumptions.isUnequal(engine.evaluate(F.Negate(expr)), F.C0)) {
      return true;
    }
    if (depth > 8) {
      return false;
    }
    if (expr.isTimes()) {
      IAST times = (IAST) expr;
      for (int i = 1; i < times.size(); i++) {
        if (!isAssumedNonZero(times.get(i), assumptions, engine, depth + 1)) {
          return false;
        }
      }
      return true;
    }
    if (expr.isPower() && expr.exponent().isReal() && !expr.exponent().isZero()) {
      return isAssumedNonZero(expr.base(), assumptions, engine, depth + 1);
    }
    return false;
  }

  private static IExpr equals(final IAST ast) {
    return Equal.equalNIL(ast.arg1(), ast.arg2(), EvalEngine.get()).orElse(ast);
  }

  public static IAST satisfiabilityInstances(IExpr booleanExpression, IAST variables,
      int maxChoices) {
    List<Assignment> assignments;
    LogicFormula lf = new LogicFormula();
    Object2IntMap<String> map;
    if (booleanExpression instanceof BDDExpr) {
      BDD bdd = ((BDDExpr) booleanExpression).toData();
      List<Variable> vars = bdd.getVariableOrder();
      final SATSolver miniSat = MiniSat.miniSat(lf.getFactory());
      miniSat.add(bdd.dnf());
      assignments = miniSat.enumerateAllModels(vars);
      map = LogicFormula.name2Position(vars);
    } else {
      Variable[] vars = lf.ast2Variable(variables);
      assignments = logicNGSatisfiabilityInstances(booleanExpression, vars, lf, maxChoices);
      map = LogicFormula.name2Position(vars);
    }
    IASTAppendable list = F.ListAlloc(assignments.size());
    for (int i = 0; i < assignments.size(); i++) {
      if (i >= maxChoices) {
        break;
      }
      appendModel(list, lf.literals2BooleanList(assignments.get(i).literals(), map), variables,
          false, maxChoices);
    }
    EvalAttributes.sort(list, Comparators.REVERSE_CANONICAL_COMPARATOR);
    return list;
  }

  /**
   * Append the model to the list. A variable which doesn't occur in the formula has no value in
   * the model (<code>Null</code>) and takes both values <code>True</code> and <code>False</code>.
   *
   * @param list the models found so far
   * @param model a list of <code>True, False, Null</code> or of rules <code>variable -&gt; value</code>
   * @param variables the variables in the order of the model
   * @param asRules if <code>true</code> the model's entries are rules
   * @param maxChoices the maximum number of models in the list
   */
  private static void appendModel(IASTAppendable list, IAST model, IAST variables,
      boolean asRules, int maxChoices) {
    if (list.argSize() >= maxChoices) {
      return;
    }
    int position = model.indexOf(S.Null);
    if (position <= 0 || position >= variables.size()) {
      list.append(model);
      return;
    }
    IExpr variable = variables.get(position);
    appendModel(list, model.setAtCopy(position, asRules ? F.Rule(variable, S.True) : S.True),
        variables, asRules, maxChoices);
    appendModel(list, model.setAtCopy(position, asRules ? F.Rule(variable, S.False) : S.False),
        variables, asRules, maxChoices);
  }

  /**
   * Convert a list of conditions or a Boolean expression, which may contain equations between
   * Boolean expressions, into a Boolean formula: a list becomes a conjunction,
   * <code>a == b == ...</code> becomes <code>Equivalent(a, b, ...)</code> and
   * <code>a != b</code> becomes <code>!Equivalent(a, b)</code>. Parts which are no Boolean
   * expressions are kept as atoms.
   *
   * @param expr the conditions
   * @param variables the variables of the formula
   * @return {@link F#NIL} if a symbol other than <code>True</code> and <code>False</code> isn't
   *         one of the <code>variables</code>
   */
  public static @AllowNIL IExpr booleanEquationsToFormula(IExpr expr, IAST variables) {
    if (expr.isSymbol()) {
      if (expr.isTrue() || expr.isFalse() || variables.indexOf(expr) > 0) {
        return expr;
      }
      return F.NIL;
    }
    if (!expr.isAST() || expr instanceof BDDExpr || expr.head() instanceof BDDExpr
        || variables.indexOf(expr) > 0) {
      return expr;
    }
    IAST ast = (IAST) expr;
    if (ast.isList()) {
      ast = ast.setAtCopy(0, S.And);
    } else if (ast.isSameHeadSizeGE(S.Equal, 3)) {
      ast = ast.setAtCopy(0, S.Equivalent);
    } else if (ast.isAST(S.Unequal, 3)) {
      ast = F.Not(F.Equivalent(ast.arg1(), ast.arg2()));
    } else if (!ast.head().isBooleanFormulaSymbol()) {
      return expr;
    }
    IASTMutable result = ast.copy();
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = booleanEquationsToFormula(ast.get(i), variables);
      if (arg.isNIL()) {
        return F.NIL;
      }
      result.set(i, arg);
    }
    return result;
  }

  /**
   * Test if <code>expr</code> is a Boolean formula whose atoms are <code>True</code>,
   * <code>False</code> or one of the <code>variables</code>.
   */
  private static boolean isBooleanFormula(IExpr expr, IAST variables) {
    if (expr.isTrue() || expr.isFalse() || variables.indexOf(expr) > 0) {
      return true;
    }
    if (expr.isSymbol()) {
      return expr.isBooleanFormula();
    }
    return expr.isAST() && expr.head().isBooleanFormulaSymbol()
        && ((IAST) expr).forAll(x -> isBooleanFormula(x, variables));
  }

  public static IAST solveInstances(IExpr booleanExpression, IAST variables,
      int maximumNumberOfResults) {
    booleanExpression = booleanEquationsToFormula(booleanExpression, variables);
    if (booleanExpression.isNIL() || !isBooleanFormula(booleanExpression, variables)) {
      return F.NIL;
    }
    LogicFormula lf = new LogicFormula();
    Variable[] vars = lf.ast2Variable(variables);
    List<Assignment> assignments =
        logicNGSatisfiabilityInstances(booleanExpression, vars, lf, maximumNumberOfResults);
    Object2IntMap<String> map = LogicFormula.name2Position(vars);
    IASTAppendable list = F.ListAlloc(assignments.size());
    for (int i = 0; i < assignments.size(); i++) {
      if (i >= maximumNumberOfResults) {
        break;
      }
      appendModel(list, lf.literals2VariableList(assignments.get(i).literals(), map), variables,
          true, maximumNumberOfResults);
    }
    EvalAttributes.sort(list, Comparators.REVERSE_CANONICAL_COMPARATOR);
    return list;
  }

  /** The forms which are written from the clauses of a conjunctive normal form. */
  private static final Set<String> CONJUNCTIVE_FORMS = Set.of("CNF", "POS", "AND", "NOR");

  /** The forms which are written from the terms of a disjunctive normal form. */
  private static final Set<String> DISJUNCTIVE_FORMS = Set.of("DNF", "SOP", "OR", "NAND");

  /** The forms with a single operator beside <code>Not</code>. */
  private static final Set<String> OPERATOR_FORMS = Set.of("AND", "OR", "NAND", "NOR");

  private static FormulaTransformation transformation(final IAST ast, EvalEngine engine) {
    int size = ast.argSize();
    if (size > 1 && ast.get(size).isString()) {
      IStringX lastArg = (IStringX) ast.get(size);
      String method = lastArg.toString();
      if (method.equals("DNF") || method.equals("SOP")) {
        return new DNFFactorization();
      } else if (method.equals("CNF") || method.equals("POS")) {
        return new BDDCNFTransformation();
      }
      Errors.printMessage(ast.topHead(), "unsupported", F.list(lastArg, S.Method), engine);
      return null;
    }
    return new DNFFactorization();
  }

  /** The names of forms which are accepted in lower case too. */
  private static final java.util.Set<String> UPPER_CASE_FORMS =
      java.util.Set.of("DNF", "SOP", "CNF", "POS", "ANF", "NAND", "NOR", "AND", "OR", "ITE", "BDT");

  public static @AllowNIL IExpr booleanConvert(final IAST ast, EvalEngine engine) throws ValidateException {
    IExpr arg1 = ast.arg1();
    boolean isFunction = false;
    if (arg1.isAST(S.Function, 2)) {
      arg1 = arg1.first();
      isFunction = true;
    }
    if (ast.isAST2() && ast.arg2().isString()) {
      final String form = ast.arg2().toString();
      final String upperCase = form.toUpperCase(java.util.Locale.ROOT);
      if (!form.equals(upperCase) && UPPER_CASE_FORMS.contains(upperCase)) {
        return booleanConvert(ast.setAtCopy(2, F.stringx(upperCase)), engine);
      }
    }
    final String method = ast.isAST2() && ast.arg2().isString() ? ast.arg2().toString() : "";
    if (DECISION_TREE_FORMS.contains(method)) {
      if (arg1.isAST() && arg1.argSize() > 0 && engine.evaluate(arg1.head()) instanceof BDDExpr) {
        // a boolean function object applied to arguments: first written as a formula
        arg1 = engine.evaluate(F.unaryAST1(S.BooleanConvert, arg1));
      }
      if (!(arg1 instanceof BDDExpr)) {
        IExpr result = decisionTree(arg1, engine);
        if (method.equals("BDT")) {
          result = andOrForm(result, new IdentityHashMap<IExpr, IExpr>(), engine);
        } else if (method.equals("IMPLIES")) {
          result = impliesForm(result, new IdentityHashMap<IExpr, IExpr>(), engine);
        }
        return isFunction ? F.Function(result) : result;
      }
    }
    if (FORMULA_FORMS.contains(method) && (arg1 instanceof BDDExpr
        || engine.evaluate(arg1.head()) instanceof BDDExpr)) {
      // a boolean function object is first written as a formula
      final IExpr formula = engine.evaluate(F.unaryAST1(S.BooleanConvert, ast.arg1()));
      return formula.isAST(S.BooleanConvert) ? F.NIL
          : booleanConvert(ast.setAtCopy(1, formula), engine);
    }
    if (arg1 instanceof BDDExpr) {
      return booleanConvertBDDExpr((BDDExpr) arg1, isFunction, arg1, ast, engine);
    } else if (arg1.head() instanceof BDDExpr) {
      return booleanConvertBDDExpr((BDDExpr) arg1.head(), isFunction, arg1, ast, engine);
    } else {
      IExpr head = engine.evaluate(arg1.head());
      if (head instanceof BDDExpr) {
        return booleanConvertBDDExpr((BDDExpr) head, isFunction, arg1, ast, engine);
      }
    }
    if (ast.isAST2() && ast.arg2().isString()) {
      if (method.equals("ANF")) {
        final IExpr result = algebraicNormalForm(arg1, engine);
        return isFunction ? F.Function(result) : result;
      }
      if (method.equals("BFF") || method.equals("BooleanFunction")) {
        LogicFormula lf = new LogicFormula();
        Formula formula = lf.expr2LogicNGFormula(arg1, true);
        if (isFunction) {
          return F.Function(BDDExpr.newInstance(slotOrderedBDD(lf, formula, arg1), false));
        }
        // the function object applied to the variables in the order they appear in the expression
        IAST variables = variablesInOrder(lf, formula, arg1);
        if (variables.argSize() == 0) {
          return formula instanceof CTrue ? S.True : formula instanceof CFalse ? S.False : F.NIL;
        }
        BDD bdd = orderedBDD(lf, formula, variables);
        return variables.apply(BDDExpr.newInstance(bdd, false));
      }
    }
    final String form =
        ast.isAST2() && ast.arg2().isString() ? ast.arg2().toString() : "DNF";
    final boolean conjunctive = CONJUNCTIVE_FORMS.contains(form);
    if (!conjunctive && !DISJUNCTIVE_FORMS.contains(form)) {
      // `1` is not a valid Boolean expression form specification.
      return Errors.printMessage(S.BooleanConvert, "bform", F.list(ast.arg2()), engine);
    }
    LogicFormula lf = new LogicFormula();
    Formula formula = lf.expr2LogicNGFormula(arg1, true)
        .transform(conjunctive ? new BDDCNFTransformation() : new DNFFactorization());
    final IExpr result = lf.normalForm2Expr(formula,
        form.equals("POS") ? "CNF" : form.equals("SOP") ? "DNF" : form, conjunctive, engine);
    return isFunction && result.isPresent() ? F.Function(result) : result;
  }

  /**
   * The forms which are written from the decision tree of nested <code>If</code>: the tree itself,
   * its <code>And</code>/<code>Or</code> form and its <code>Implies</code> form.
   */
  private static final Set<String> DECISION_TREE_FORMS = Set.of("IF", "BDT", "IMPLIES");

  /** The forms a boolean function object is converted to by way of its formula. */
  private static final Set<String> FORMULA_FORMS =
      Set.of("ANF", "AND", "OR", "NAND", "NOR", "IF", "BDT", "IMPLIES");

  /**
   * The algebraic normal form of a boolean expression: an <code>Xor</code> of different variables
   * and <code>And</code>s of them, the shorter ones first, negated with <code>Not</code> if the
   * expression is <code>True</code> where all variables are <code>False</code>. With the variables
   * in canonical order each boolean function has exactly one such form.
   *
   * <p>
   * With <code>f0</code> and <code>f1</code> for the function where the variable <code>v</code> is
   * <code>False</code> and <code>True</code>, the form of <code>f</code> is
   * <code>f0 Xor (v And (f0 Xor f1))</code>; common terms of <code>f0</code> and <code>f1</code>
   * cancel.
   */
  private static IExpr algebraicNormalForm(IExpr expr, EvalEngine engine) {
    final LogicFormula lf = new LogicFormula();
    final Formula formula = lf.expr2LogicNGFormula(expr, true);
    final IASTMutable variables = variablesInOrder(lf, formula, expr).copy();
    if (variables.argSize() == 0) {
      return formula instanceof CTrue ? S.True : S.False;
    }
    EvalAttributes.sort(variables);
    final Map<Variable, Integer> positions = new HashMap<Variable, Integer>();
    for (int i = 1; i < variables.size(); i++) {
      positions.put(lf.symbol2variableMap.get(variables.get(i)), i);
    }
    final Set<BitSet> terms = new HashSet<BitSet>(
        algebraicTerms(orderedBDD(lf, formula, variables).toLngBdd(), positions,
            new HashMap<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, Set<BitSet>>(),
            engine));
    // the term without variables is True
    final boolean negated = terms.remove(new BitSet());
    final List<BitSet> sorted = new ArrayList<BitSet>(terms);
    sorted.sort((a, b) -> {
      if (a.cardinality() != b.cardinality()) {
        return Integer.compare(a.cardinality(), b.cardinality());
      }
      final BitSet difference = (BitSet) a.clone();
      difference.xor(b);
      return difference.isEmpty() ? 0 : a.get(difference.nextSetBit(0)) ? -1 : 1;
    });
    final IASTAppendable xor = F.ast(S.Xor, sorted.size());
    for (BitSet term : sorted) {
      final IASTAppendable and = F.ast(S.And, term.cardinality());
      for (int i = term.nextSetBit(0); i >= 0; i = term.nextSetBit(i + 1)) {
        and.append(variables.get(i));
      }
      xor.append(and.argSize() == 1 ? and.arg1() : and);
    }
    final IExpr result =
        xor.argSize() == 0 ? S.False : xor.argSize() == 1 ? xor.arg1() : xor;
    return negated ? F.Not(result) : result;
  }

  /** The terms of the algebraic normal form of a decision diagram, each a set of variables. */
  private static Set<BitSet> algebraicTerms(
      org.logicng.knowledgecompilation.bdds.datastructures.BDDNode node,
      Map<Variable, Integer> positions,
      Map<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, Set<BitSet>> known,
      EvalEngine engine) {
    if (!node.isInnerNode()) {
      return node.label() instanceof CTrue ? Set.of(new BitSet()) : Set.of();
    }
    Set<BitSet> terms = known.get(node);
    if (terms == null) {
      engine.checkTimeLimit();
      final Set<BitSet> low = algebraicTerms(node.low(), positions, known, engine);
      final Set<BitSet> difference = new HashSet<BitSet>(low);
      for (BitSet term : algebraicTerms(node.high(), positions, known, engine)) {
        if (!difference.remove(term)) {
          difference.add(term);
        }
      }
      final int position = positions.get((Variable) node.label());
      terms = new HashSet<BitSet>(low);
      for (BitSet term : difference) {
        final BitSet product = (BitSet) term.clone();
        product.set(position);
        terms.add(product);
      }
      if (terms.size() > Config.MAX_AST_SIZE) {
        throw new ASTElementLimitExceeded(terms.size());
      }
      known.put(node, terms);
    }
    return terms;
  }

  /**
   * The variables of a formula as expressions, in the order they first appear in
   * <code>expr</code>, depth first and from left to right. A variable which doesn't appear as
   * such, follows in canonical order.
   */
  private static IAST variablesInOrder(LogicFormula lf, Formula formula, IExpr expr) {
    SortedSet<Variable> variables = formula.variables();
    IASTAppendable list = F.ListAlloc(variables.size());
    Set<Variable> seen = new HashSet<Variable>();
    collectVariables(expr, lf, variables, seen, list);
    if (seen.size() < variables.size()) {
      IASTAppendable rest = F.ListAlloc(variables.size() - seen.size());
      for (Variable variable : variables) {
        if (!seen.contains(variable)) {
          rest.append(lf.mapToSymbol(variable));
        }
      }
      EvalAttributes.sort(rest);
      list.appendArgs(rest);
    }
    return list;
  }

  private static void collectVariables(IExpr expr, LogicFormula lf, Set<Variable> variables,
      Set<Variable> seen, IASTAppendable list) {
    Variable variable = lf.symbol2variableMap.get(expr);
    if (variable != null) {
      if (variables.contains(variable) && seen.add(variable)) {
        list.append(lf.mapToSymbol(variable));
      }
      return;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      for (int i = 1; i < ast.size(); i++) {
        collectVariables(ast.get(i), lf, variables, seen, list);
      }
    }
  }

  /**
   * The decision diagram of a formula which tests the variables in the order of the list
   * <code>variables</code>.
   */
  private static BDD orderedBDD(LogicFormula lf, Formula formula, IAST variables) {
    List<Variable> ordering = new ArrayList<Variable>(variables.argSize());
    for (int i = 1; i < variables.size(); i++) {
      ordering.add(lf.symbol2variableMap.get(variables.get(i)));
    }
    org.logicng.knowledgecompilation.bdds.jbuddy.BDDKernel kernel =
        new org.logicng.knowledgecompilation.bdds.jbuddy.BDDKernel(lf.getFactory(), ordering, 1000,
            1000);
    return org.logicng.knowledgecompilation.bdds.BDDFactory.build(formula, kernel);
  }

  /** The most arguments of a function whose decision diagram includes the unused slots. */
  private static final int MAX_SLOTS = 64;

  /**
   * The decision diagram of the body of a pure function. It tests the slots <code>#1, #2, ...</code>
   * in this order, and then the other variables. Slots which don't appear are included, unless the
   * highest slot number is larger than {@link #MAX_SLOTS}.
   */
  private static BDD slotOrderedBDD(LogicFormula lf, Formula formula, IExpr body) {
    IAST variables = variablesInOrder(lf, formula, body);
    int slots = 0;
    for (int i = 1; i < variables.size(); i++) {
      slots = Math.max(slots, variables.get(i).intSlot().toInt());
    }
    if (slots == 0) {
      return formula.bdd();
    }
    IASTAppendable ordering = F.ListAlloc(variables.argSize());
    if (slots <= MAX_SLOTS) {
      for (int i = 1; i <= slots; i++) {
        IExpr slot = F.Slot(i);
        // an unused slot isn't known to the formula
        lf.expr2LogicNGFormula(slot, true);
        ordering.append(slot);
      }
    } else {
      ordering.appendArgs(variables.select(x -> x.isSlot()));
      EvalAttributes.sort(ordering);
    }
    ordering.appendArgs(variables.select(x -> !x.isSlot()));
    return orderedBDD(lf, formula, ordering);
  }

  /**
   * A boolean expression as a binary decision tree: the Shannon decomposition
   * <code>If(v, f(v=True), f(v=False))</code> on the variables in the order they appear in
   * <code>expr</code>, where a variable
   * the remaining function does not depend on is not tested. The leaves are <code>True</code> and
   * <code>False</code>.
   */
  private static IExpr decisionTree(IExpr expr, EvalEngine engine) {
    LogicFormula lf = new LogicFormula();
    Formula formula = lf.expr2LogicNGFormula(expr, true);
    BDD bdd = orderedBDD(lf, formula, variablesInOrder(lf, formula, expr));
    org.logicng.knowledgecompilation.bdds.datastructures.BDDNode root = bdd.toLngBdd();
    Map<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, Long> sizes =
        new HashMap<>();
    long size = decisionTreeSize(root, sizes, engine);
    if (size > Config.MAX_AST_SIZE) {
      throw new ASTElementLimitExceeded(size);
    }
    return decisionTree(root, lf,
        new HashMap<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, IExpr>(), engine);
  }

  /** The number of nodes of the tree which the decision diagram node unfolds into. */
  private static long decisionTreeSize(
      org.logicng.knowledgecompilation.bdds.datastructures.BDDNode node,
      Map<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, Long> sizes,
      EvalEngine engine) {
    if (!node.isInnerNode()) {
      return 1L;
    }
    Long size = sizes.get(node);
    if (size == null) {
      engine.checkTimeLimit();
      long high = decisionTreeSize(node.high(), sizes, engine);
      long low = decisionTreeSize(node.low(), sizes, engine);
      size = Math.min(Long.MAX_VALUE / 2, high + low + 2L);
      sizes.put(node, size);
    }
    return size;
  }

  private static IExpr decisionTree(org.logicng.knowledgecompilation.bdds.datastructures.BDDNode node,
      LogicFormula lf,
      Map<org.logicng.knowledgecompilation.bdds.datastructures.BDDNode, IExpr> trees,
      EvalEngine engine) {
    if (!node.isInnerNode()) {
      return node.label() instanceof CTrue ? S.True : S.False;
    }
    IExpr tree = trees.get(node);
    if (tree == null) {
      engine.checkTimeLimit();
      tree = F.If(lf.mapToSymbol((Variable) node.label()),
          decisionTree(node.high(), lf, trees, engine),
          decisionTree(node.low(), lf, trees, engine));
      trees.put(node, tree);
    }
    return tree;
  }

  /**
   * The decision tree <code>If(c, a, b)</code> written with <code>And</code>, <code>Or</code> and
   * <code>Not</code>: <code>(c &amp;&amp; a) || (!c &amp;&amp; b)</code>, where a branch
   * <code>True</code> leaves the literal <code>c</code> or <code>!c</code> alone and a branch
   * <code>False</code> is left out.
   *
   * @param trees the forms of the subtrees already written; the tree shares its subtrees
   */
  private static IExpr andOrForm(IExpr tree, Map<IExpr, IExpr> trees, EvalEngine engine) {
    return treeForm(tree, trees, engine, (condition, high, low) -> {
      final IExpr notCondition = negateLiteral(condition);
      // null for a branch False, which is left out
      IExpr highPart = high.isTrue() ? condition
          : high.isFalse() ? null : flatAnd(condition, andOrForm(high, trees, engine));
      IExpr lowPart = low.isTrue() ? notCondition
          : low.isFalse() ? null : flatAnd(notCondition, andOrForm(low, trees, engine));
      if (highPart == null) {
        return lowPart != null ? lowPart : S.False;
      }
      return lowPart == null ? highPart : F.Or(highPart, lowPart);
    });
  }

  /** The form of one node <code>If(condition, high, low)</code> of a decision tree. */
  private interface NodeForm {
    IExpr of(IExpr condition, IExpr high, IExpr low);
  }

  /**
   * The form of a decision tree: a leaf stays as it is, the form of a node
   * <code>If(c, a, b)</code> is computed once and remembered in <code>trees</code>.
   */
  private static IExpr treeForm(IExpr tree, Map<IExpr, IExpr> trees, EvalEngine engine,
      NodeForm nodeForm) {
    if (!tree.isAST(S.If, 4)) {
      return tree;
    }
    IExpr result = trees.get(tree);
    if (result == null) {
      engine.checkTimeLimit();
      final IAST node = (IAST) tree;
      result = nodeForm.of(node.arg1(), node.arg2(), node.arg3());
      trees.put(tree, result);
    }
    return result;
  }

  /** <code>x &amp;&amp; y</code>, with the arguments of a conjunction <code>y</code> spliced in. */
  private static IExpr flatAnd(IExpr x, IExpr y) {
    if (y.isAnd()) {
      IASTAppendable and = F.And();
      and.append(x);
      and.appendArgs((IAST) y);
      return and;
    }
    return F.And(x, y);
  }

  /** The negation of a literal or a formula: a double negation cancels. */
  private static IExpr negateLiteral(IExpr expr) {
    if (expr.isNot()) {
      return expr.first();
    }
    if (expr.isTrue()) {
      return S.False;
    }
    if (expr.isFalse()) {
      return S.True;
    }
    return F.Not(expr);
  }

  /**
   * The decision tree <code>If(c, a, b)</code> written with <code>Implies</code> and
   * <code>Not</code> only: <code>Implies(Implies(c, !a), !Implies(!c, !b))</code>, which is
   * <code>(c &amp;&amp; a) || (!c &amp;&amp; b)</code>. A branch <code>True</code> or
   * <code>False</code> gives a single implication, the branches <code>True, False</code> the
   * literal <code>c</code> and <code>False, True</code> the literal <code>!c</code>. A double
   * negation cancels.
   *
   * @param trees the forms of the subtrees already written; the tree shares its subtrees
   */
  private static IExpr impliesForm(IExpr tree, Map<IExpr, IExpr> trees, EvalEngine engine) {
    return treeForm(tree, trees, engine, (condition, high, low) -> {
      if (high.isTrue() && low.isFalse()) {
        return condition;
      }
      if (high.isFalse() && low.isTrue()) {
        return negateLiteral(condition);
      }
      if (high.isTrue()) {
        // c || b
        return F.Implies(negateLiteral(condition), impliesForm(low, trees, engine));
      }
      if (low.isTrue()) {
        // !c || a
        return F.Implies(condition, impliesForm(high, trees, engine));
      }
      if (low.isFalse()) {
        // c && a
        return negateLiteral(
            F.Implies(condition, negateLiteral(impliesForm(high, trees, engine))));
      }
      if (high.isFalse()) {
        // !c && b
        return negateLiteral(F.Implies(negateLiteral(condition),
            negateLiteral(impliesForm(low, trees, engine))));
      }
      return F.Implies(F.Implies(condition, negateLiteral(impliesForm(high, trees, engine))),
          negateLiteral(F.Implies(negateLiteral(condition),
              negateLiteral(impliesForm(low, trees, engine)))));
    });
  }

  private static @AllowNIL IExpr booleanConvertBDDExpr(BDDExpr head, boolean isFunction, IExpr arg1,
      final IAST booleanConvertAST, EvalEngine engine) {
    IExpr temp = booleanConvert(head, isFunction, booleanConvertAST, engine);
    if (temp.isPresent()) {
      if (arg1.size() > 0) {
        List<Variable> variableOrder = head.toData().getVariableOrder();
        if (arg1.argSize() > 0 && arg1.argSize() == variableOrder.size()) {
          // the function applied to arguments: the formula of the function with the arguments
          // put in for its variables, all at once
          IExpr formula = temp.isAST(S.Function, 2) ? temp.first() : temp;
          IASTAppendable rules = F.ListAlloc(variableOrder.size());
          for (int i = 0; i < variableOrder.size(); i++) {
            rules.append(
                F.Rule(LogicFormula.variableToExpr(variableOrder.get(i)), ((IAST) arg1).get(i + 1)));
          }
          return engine.evaluate(formula.replaceAll(rules).orElse(formula));
        }
        return ((IAST) arg1).setAtCopy(0, temp);
      }
      return temp;
    }
    return F.NIL;
  }

  private static @AllowNIL IExpr booleanConvert(IExpr arg1, boolean isFunction, final IAST ast,
      EvalEngine engine) {
    FormulaTransformation transformation = transformation(ast, engine);
    if (transformation != null) {
      final BDDExpr bddExpr;
      if (arg1 instanceof BDDExpr) {
        bddExpr = (BDDExpr) arg1;
      } else {
        bddExpr = (BDDExpr) arg1.head();
      }
      final BDD data = bddExpr.toData();
      List<Variable> variableOrder = data.getVariableOrder();
      LogicFormula lf = new LogicFormula(variableOrder);
      Formula formula = null;
      if (transformation instanceof BDDCNFTransformation) {
        formula = data.cnf();
      } else if (transformation instanceof DNFFactorization) {
        formula = data.dnf();
      }
      if (formula != null) {
        IExpr result;
        if (transformation instanceof BDDCNFTransformation) {
          result = lf.factorSimplifyCNF(formula);
        } else if (transformation instanceof DNFFactorization) {
          result = lf.factorSimplifyDNF(formula);
        } else {
          result = lf.booleanFunction2Expr(formula);
        }
        if (arg1 instanceof BDDExpr) {
          return bddExpr.isPureBooleanFunction() || isFunction ? F.Function(result) : result;
        }
        return ((IAST) arg1).setAtCopy(0, F.Function(result));
      }
    }
    return F.NIL;
  }

  public static List<Assignment> logicNGSatisfiabilityInstances(IExpr booleanExpression,
      Variable[] vars, LogicFormula lf, int maxChoices) {

    final Formula formula = lf.expr2LogicNGFormula(booleanExpression, true);
    final SATSolver miniSat = MiniSat.miniSat(lf.getFactory());
    miniSat.add(formula);
    return miniSat.enumerateAllModels(vars);
  }

  public static IAST xorToDNF(IAST xorForm) {
    int size = xorForm.argSize();
    if (size > 2) {
      if (size <= 15) {
        IASTAppendable orAST = F.Or();
        final int allBits = FULL_BITSETS[size - 1];
        for (int i = allBits; i >= 0; i--) {
          int singleBit = 0b1;
          int count = 0;
          for (int j = 0; j < size; j++) {
            if ((singleBit & i) != 0) {
              count++;
            }
            singleBit <<= 1;
          }
          if ((count & 1) == 1) {
            IASTMutable andAST = F.astMutable(S.And, size);
            singleBit = 0b1;
            int startPos = 1;
            int startNotPos = count + 1;
            for (int j = 0; j < size; j++) {
              if ((singleBit & i) == 0) {
                andAST.set(startNotPos++, F.Not(xorForm.get(j + 1)));
              } else {
                andAST.set(startPos++, xorForm.get(j + 1));
              }
              singleBit <<= 1;
            }
            orAST.append(andAST);
          }
        }

        return orAST;
      }
      throw new ASTElementLimitExceeded(Short.MAX_VALUE);
    }
    IExpr arg1 = xorForm.arg1();
    IExpr arg2 = xorForm.arg2();
    return F.Or(F.And(arg1, F.Not(arg2)), F.And(F.Not(arg1), arg2));
  }

  public static void initialize() {
    Initializer.init();
  }

  private BooleanFunctions() {}
}
