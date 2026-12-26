package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <pre>
 * <code>RecurrenceTable(eqns, a(n), {n, nmin, nmax})
 * </code>
 * </pre>
 *
 * <blockquote>
 * <p>
 * generates a list of values of <code>a(n)</code> for successive <code>n</code> based on solving
 * the recurrence equations <code>eqns</code>.
 * </p>
 * </blockquote>
 *
 * <pre>
 * <code>RecurrenceTable(eqns, {a, b, ...}, {n, nmin, nmax})
 * </code>
 * </pre>
 *
 * <blockquote>
 * <p>
 * generates a list of the values <code>{a(n), b(n), ...}</code> of a system of recurrences.
 * </p>
 * </blockquote>
 *
 * <pre>
 * <code>RecurrenceTable(eqns, a, {n, nmin, nmax}, {k, kmin, kmax})
 * </code>
 * </pre>
 *
 * <blockquote>
 * <p>
 * generates the array of the values <code>a(n, k)</code> of a recurrence in two indices, whose
 * initial conditions may be whole rows <code>a(0, k)==f(k)</code> or columns
 * <code>a(n, 0)==g(n)</code>.
 * </p>
 * </blockquote>
 *
 * <p>
 * The option <code>DependentVariables-&gt;{a, b, ...}</code> names the heads of a system of which
 * the table shows only some.
 * </p>
 *
 * <h3>Examples</h3>
 *
 * <pre>
 * <code>&gt;&gt; RecurrenceTable({a(n+1)==3*a(n), a(1)==7}, a(n), {n, 1, 5})
 * {7,21,63,189,567}
 * </code>
 * </pre>
 */
public class RecurrenceTable extends AbstractFunctionEvaluator {

  /** The maximum number of computed values */
  private static final int MAX_VALUES = 100000;

  /**
   * A term <code>a(n+k)</code> (<code>relative</code>) or <code>a(k)</code> of a recurrence, which
   * is replaced by the symbol <code>dummy</code>.
   */
  private static final class Term {
    final int head;
    final int k;
    final boolean relative;
    final ISymbol dummy;

    Term(int head, int k, boolean relative) {
      this.head = head;
      this.k = k;
      this.relative = relative;
      this.dummy = F.Dummy();
    }

    int index(int nValue) {
      return relative ? nValue + k : k;
    }
  }

  /**
   * A recurrence equation with its terms replaced by dummy symbols, which determines the head
   * <code>head</code> at the shift <code>top</code>.
   */
  private static final class Recurrence {
    final IExpr equation;
    final List<Term> terms;
    int head = -1;
    int top;
    /** the right-hand side if the equation is explicit in <code>head(n+top)</code> */
    IExpr explicit = F.NIL;
    Term unknown;

    Recurrence(IExpr equation, List<Term> terms) {
      this.equation = equation;
      this.terms = terms;
    }
  }

  public RecurrenceTable() {}

  /** Write a chain like <code>a(0)==a(1)==1</code> as <code>a(0)==a(1), a(1)==1</code>. */
  private static IAST withoutEquationChains(IAST equations) {
    if (!equations.exists(x -> x.isAST(S.Equal) && x.argSize() > 2)) {
      return equations;
    }
    IASTAppendable result = F.ListAlloc(equations.argSize() + 4);
    for (IExpr equation : equations) {
      if (equation.isAST(S.Equal) && equation.argSize() > 2) {
        IAST chain = (IAST) equation;
        for (int i = 2; i < chain.size(); i++) {
          result.append(F.Equal(chain.get(i - 1), chain.get(i)));
        }
      } else {
        result.append(equation);
      }
    }
    return result;
  }

  private static int headIndex(IExpr expr, IAST heads) {
    if (expr.isAST1()) {
      for (int i = 1; i < heads.size(); i++) {
        if (expr.head().equals(heads.get(i))) {
          return i - 1;
        }
      }
    }
    return -1;
  }

  /**
   * Replace the terms <code>a(n+k)</code> and <code>a(k)</code> of the heads by dummy symbols.
   *
   * @return {@link F#NIL} if a term has an argument which is neither
   */
  private static IExpr replaceTerms(IExpr equation, IAST heads, IExpr n, List<Term> terms,
      EvalEngine engine) {
    Map<IExpr, Term> seen = new HashMap<IExpr, Term>();
    boolean[] valid = new boolean[] {true};
    IExpr result = F.subst(equation, x -> {
      int h = headIndex(x, heads);
      if (h < 0) {
        return F.NIL;
      }
      Term term = seen.get(x);
      if (term == null) {
        IExpr arg = x.first();
        boolean relative = !arg.isFree(n);
        int k = relative ? engine.evaluate(F.Subtract(arg, n)).toIntDefault() : arg.toIntDefault();
        if (k == Integer.MIN_VALUE) {
          valid[0] = false;
          return F.NIL;
        }
        term = new Term(h, k, relative);
        seen.put(x, term);
        terms.add(term);
      }
      return term.dummy;
    });
    return valid[0] ? result : F.NIL;
  }

  /**
   * Choose the head a recurrence determines: the term which stands alone on one side, or else the
   * term with the largest shift of a head no other recurrence determines.
   */
  private static boolean assignHead(Recurrence recurrence, boolean[] assigned) {
    IExpr lhs = recurrence.equation.first();
    IExpr rhs = recurrence.equation.second();
    for (int side = 0; side < 2; side++) {
      IExpr single = side == 0 ? lhs : rhs;
      IExpr other = side == 0 ? rhs : lhs;
      for (Term term : recurrence.terms) {
        if (term.relative && single.equals(term.dummy) && !assigned[term.head]
            && other.isFree(term.dummy) && isTopShift(recurrence, term)) {
          assign(recurrence, term, assigned);
          recurrence.explicit = other;
          return true;
        }
      }
    }
    Term best = null;
    for (Term term : recurrence.terms) {
      if (term.relative && !assigned[term.head] && (best == null || term.k > best.k)) {
        best = term;
      }
    }
    if (best == null || !isTopShift(recurrence, best)) {
      return false;
    }
    assign(recurrence, best, assigned);
    return true;
  }

  private static boolean isTopShift(Recurrence recurrence, Term term) {
    for (Term t : recurrence.terms) {
      if (t.relative && t.head == term.head && t.k > term.k) {
        return false;
      }
    }
    return true;
  }

  private static void assign(Recurrence recurrence, Term term, boolean[] assigned) {
    recurrence.head = term.head;
    recurrence.top = term.k;
    recurrence.unknown = term;
    assigned[term.head] = true;
  }

  /**
   * The values of the initial conditions. A condition whose one side is a term
   * <code>a(k)</code> is evaluated as soon as the terms of its other side have values, so
   * <code>a(2)==a(1)+1</code> may refer to other conditions; the rest are solved together.
   *
   * @return <code>false</code> if the conditions don't determine their terms
   */
  private static boolean initialValues(List<IExpr> conditions, IAST heads,
      List<Map<Integer, IExpr>> values, EvalEngine engine) {
    List<IExpr> open = new ArrayList<IExpr>(conditions);
    boolean progress = true;
    while (progress && !open.isEmpty()) {
      progress = false;
      for (int i = 0; i < open.size(); i++) {
        IExpr condition = open.get(i);
        for (int side = 1; side <= 2; side++) {
          IExpr single = condition.getAt(side);
          IExpr other = condition.getAt(3 - side);
          int h = headIndex(single, heads);
          int k = h < 0 ? Integer.MIN_VALUE : single.first().toIntDefault();
          if (k == Integer.MIN_VALUE) {
            continue;
          }
          IExpr value = knownTerms(other, heads, values);
          if (value.isPresent() && !values.get(h).containsKey(k)) {
            values.get(h).put(k, engine.evaluate(value));
            open.remove(i--);
            progress = true;
            break;
          }
        }
      }
    }
    if (open.isEmpty()) {
      return true;
    }
    // conditions which are no explicit assignments
    IASTAppendable equations = F.ListAlloc(open.size());
    for (IExpr condition : open) {
      equations.append(knownTerms(condition, heads, values));
    }
    IASTAppendable unknowns = F.ListAlloc();
    for (IExpr condition : open) {
      collectTerms(condition, heads, unknowns);
    }
    if (unknowns.isEmpty() || unknowns.argSize() != equations.argSize()) {
      return false;
    }
    IExpr solution = engine.evaluate(F.SolveDistinct(equations, unknowns));
    if (!solution.isListOfLists() || solution.argSize() < 1) {
      return false;
    }
    for (IExpr rule : (IAST) solution.first()) {
      IExpr term = rule.first();
      int h = headIndex(term, heads);
      if (h < 0 || !rule.second().isFree(x -> headIndex(x, heads) >= 0, true)) {
        return false;
      }
      values.get(h).put(term.first().toIntDefault(), rule.second());
    }
    return true;
  }

  /**
   * The values of the initial conditions of every head.
   *
   * @return <code>null</code> if the conditions don't determine their terms
   */
  private static List<Map<Integer, IExpr>> initialValues(List<IExpr> conditions, IAST heads,
      EvalEngine engine) {
    List<Map<Integer, IExpr>> values = new ArrayList<Map<Integer, IExpr>>(heads.argSize());
    for (int h = 0; h < heads.argSize(); h++) {
      values.add(new HashMap<Integer, IExpr>());
    }
    return initialValues(conditions, heads, values, engine) ? values : null;
  }

  /** Append the distinct terms <code>a(k)</code> of the heads in <code>expr</code>. */
  private static void collectTerms(IExpr expr, IAST heads, IASTAppendable terms) {
    if (headIndex(expr, heads) >= 0) {
      if (expr.first().isInteger() && !terms.contains(expr)) {
        terms.append(expr);
      }
    } else if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        collectTerms(arg, heads, terms);
      }
    }
  }

  /**
   * Replace the terms <code>a(k)</code> by their values.
   *
   * @return {@link F#NIL} if a term has no value yet
   */
  private static IExpr knownTerms(IExpr expr, IAST heads, List<Map<Integer, IExpr>> values) {
    boolean[] known = new boolean[] {true};
    IExpr result = F.subst(expr, x -> {
      int h = headIndex(x, heads);
      if (h < 0) {
        return F.NIL;
      }
      int k = x.first().toIntDefault();
      IExpr value = k == Integer.MIN_VALUE ? null : values.get(h).get(k);
      if (value == null) {
        known[0] = false;
        return F.NIL;
      }
      return value;
    });
    return known[0] ? result : F.NIL;
  }

  /**
   * The value of <code>recurrence.head(index)</code> from the recurrence: directly from the
   * explicit right-hand side, or else by solving the equation for it.
   *
   * @return {@link F#NIL} if a value it depends on isn't known yet, or the equation has no
   *         solution
   */
  private static IExpr step(Recurrence recurrence, int index, IExpr n,
      List<Map<Integer, IExpr>> values, EvalEngine engine) {
    final int nValue = index - recurrence.top;
    Map<IExpr, IExpr> substitution = new HashMap<IExpr, IExpr>();
    substitution.put(n, F.ZZ(nValue));
    for (Term term : recurrence.terms) {
      if (term == recurrence.unknown) {
        continue;
      }
      int j = term.index(nValue);
      if (term.head == recurrence.head && j == index) {
        return F.NIL;
      }
      IExpr value = values.get(term.head).get(j);
      if (value == null) {
        return F.NIL;
      }
      substitution.put(term.dummy, value);
    }
    if (recurrence.explicit.isPresent()) {
      return engine.evaluate(F.subst(recurrence.explicit, substitution));
    }
    IExpr equation = engine.evaluate(F.subst(recurrence.equation, substitution));
    IExpr solution = engine.evaluate(F.SolveDistinct(equation, recurrence.unknown.dummy));
    if (!solution.isListOfLists() || solution.argSize() < 1
        || !solution.first().first().isRuleAST()) {
      return F.NIL;
    }
    return solution.first().first().second();
  }

  /**
   * Append the values of the only head <code>h</code> from <code>first</code> down to
   * <code>last</code>: the recurrence is solved for its term with the smallest shift.
   *
   * @return <code>false</code> if a value isn't determined
   */
  private static boolean stepBack(Recurrence recurrence, int h, int first, int last, IExpr n,
      List<Map<Integer, IExpr>> values, EvalEngine engine) {
    if (recurrence == null) {
      return false;
    }
    Term lowest = null;
    for (Term term : recurrence.terms) {
      if (!term.relative) {
        return false;
      }
      if (lowest == null || term.k < lowest.k) {
        lowest = term;
      }
    }
    if (lowest == null) {
      return false;
    }
    Map<Integer, IExpr> headValues = values.get(h);
    for (int index = first; index >= last; index--) {
      engine.checkTimeLimit();
      final int nValue = index - lowest.k;
      Map<IExpr, IExpr> substitution = new HashMap<IExpr, IExpr>();
      substitution.put(n, F.ZZ(nValue));
      for (Term term : recurrence.terms) {
        int j = term.index(nValue);
        substitution.put(term.dummy, j == index ? lowest.dummy : headValues.get(j));
        if (substitution.get(term.dummy) == null) {
          return false;
        }
      }
      IExpr equation = engine.evaluate(F.subst(recurrence.equation, substitution));
      IExpr solution = engine.evaluate(F.SolveDistinct(equation, lowest.dummy));
      if (!solution.isListOfLists() || solution.argSize() != 1
          || !solution.first().first().isRuleAST()) {
        return false;
      }
      IExpr value = solution.first().first().second();
      if (!value.isFree(lowest.dummy, true)) {
        return false;
      }
      headValues.put(index, value);
    }
    return true;
  }

  /**
   * A term <code>a(n+dn, k+dk)</code> of a recurrence in two indices, which is replaced by the
   * symbol <code>dummy</code>.
   */
  private static final class Term2 {
    final int dn;
    final int dk;
    final ISymbol dummy = F.Dummy();

    Term2(int dn, int dk) {
      this.dn = dn;
      this.dk = dk;
    }
  }

  /** The cell <code>(row, column)</code> as a key which sorts rows first, columns second. */
  private static long cell(long row, long column) {
    return (row << 32) + column;
  }

  private static int cellRow(long cell) {
    return (int) ((cell + (1L << 31)) >> 32);
  }

  private static int cellColumn(long cell) {
    return (int) (cell - ((long) cellRow(cell) << 32));
  }

  private static boolean isTableIterator(IExpr iterator) {
    return iterator.isList() && iterator.argSize() >= 2 && iterator.argSize() <= 3
        && iterator.first().isSymbol();
  }

  /**
   * The table of a recurrence in two indices. Its largest term <code>a(n+dn, k+dk)</code>
   * (<code>dn</code> first) is the one the recurrence determines. All other equations are
   * conditions on a row, a column or a single cell. Only the cells the table depends on are
   * computed, because a condition like <code>a(0, k)==1/k</code> need not be defined everywhere.
   *
   * @return {@link F#NIL} if the equations have another form or don't determine the table
   */
  private static IExpr twoIndexTable(IAST equations, IExpr function, IExpr iterator1,
      IExpr iterator2, EvalEngine engine) {
    if (!isTableIterator(iterator1) || !isTableIterator(iterator2)) {
      return F.NIL;
    }
    final IExpr n = iterator1.first();
    final IExpr k = iterator2.first();
    final IExpr head;
    if (function.isSymbol()) {
      head = function;
    } else if (function.isAST2() && function.first().equals(n) && function.second().equals(k)) {
      head = function.head();
    } else {
      return F.NIL;
    }
    final int nMin = iterator1.isAST2() ? 1 : engine.evaluate(iterator1.second()).toIntDefault();
    final int nMax = engine.evaluate(iterator1.last()).toIntDefault();
    final int kMin = iterator2.isAST2() ? 1 : engine.evaluate(iterator2.second()).toIntDefault();
    final int kMax = engine.evaluate(iterator2.last()).toIntDefault();
    if (!F.isPresent(nMin) || !F.isPresent(nMax) || !F.isPresent(kMin) || !F.isPresent(kMax)) {
      return F.NIL;
    }
    if (nMax < nMin) {
      return F.CEmptyList;
    }
    if ((nMax - (long) nMin + 1) * (kMax - (long) kMin + 1) > MAX_VALUES) {
      return F.NIL;
    }

    IExpr recurrence = F.NIL;
    List<Term2> terms = new ArrayList<Term2>();
    Map<Integer, IExpr> rows = new HashMap<Integer, IExpr>();
    Map<Integer, IExpr> columns = new HashMap<Integer, IExpr>();
    Map<Long, IExpr> cells = new HashMap<Long, IExpr>();
    for (int i = 1; i < equations.size(); i++) {
      IExpr equation = equations.get(i);
      if (!equation.isEqual() || !equation.isAST2()) {
        return F.NIL;
      }
      List<Term2> equationTerms = new ArrayList<Term2>();
      IExpr replaced = replaceTerms2(equation, head, n, k, equationTerms, engine);
      if (replaced.isPresent()) {
        if (recurrence.isPresent()) {
          return F.NIL;
        }
        recurrence = replaced;
        terms = equationTerms;
      } else if (!addCondition(equation, head, n, k, rows, columns, cells)) {
        return F.NIL;
      }
    }
    if (recurrence.isNIL()) {
      return F.NIL;
    }
    Term2 top = terms.get(0);
    for (Term2 term : terms) {
      if (term.dn > top.dn || (term.dn == top.dn && term.dk > top.dk)) {
        top = term;
      }
    }
    int firstRow = Integer.MAX_VALUE;
    for (int row : rows.keySet()) {
      firstRow = Math.min(firstRow, row);
    }
    for (long key : cells.keySet()) {
      firstRow = Math.min(firstRow, cellRow(key));
    }

    // the cells the table depends on
    java.util.TreeSet<Long> needed = new java.util.TreeSet<Long>();
    java.util.ArrayDeque<Long> open = new java.util.ArrayDeque<Long>();
    for (int row = nMax; row >= nMin; row--) {
      for (int column = kMax; column >= kMin; column--) {
        open.push(cell(row, column));
      }
    }
    while (!open.isEmpty()) {
      engine.checkTimeLimit();
      long key = open.pop();
      if (!needed.add(key)) {
        continue;
      }
      if (needed.size() > MAX_VALUES) {
        return F.NIL;
      }
      int row = cellRow(key);
      int column = cellColumn(key);
      if (cells.containsKey(key) || rows.containsKey(row) || columns.containsKey(column)) {
        continue;
      }
      if (row < firstRow) {
        return F.NIL;
      }
      for (Term2 term : terms) {
        if (term != top) {
          open.push(cell((long) row + term.dn - top.dn, (long) column + term.dk - top.dk));
        }
      }
    }

    try {
      Map<Long, IExpr> values = new HashMap<Long, IExpr>();
      for (long key : needed) {
        engine.checkTimeLimit();
        int row = cellRow(key);
        int column = cellColumn(key);
        IExpr value = cells.get(key);
        if (value == null && rows.containsKey(row)) {
          value = F.subst(rows.get(row), k, F.ZZ(column));
        }
        if (value == null && columns.containsKey(column)) {
          value = F.subst(columns.get(column), n, F.ZZ(row));
        }
        if (value == null) {
          value = stepTwoIndex(recurrence, terms, top, row, column, n, k, values, engine);
          if (value.isNIL()) {
            return F.NIL;
          }
        }
        values.put(key, engine.evaluate(value));
      }
      IASTAppendable result = F.ListAlloc(nMax - nMin + 1);
      for (int row = nMin; row <= nMax; row++) {
        IASTAppendable line = F.ListAlloc(Math.max(0, kMax - kMin + 1));
        for (int column = kMin; column <= kMax; column++) {
          line.append(values.get(cell(row, column)));
        }
        result.append(line);
      }
      if (!equations.isFree(x -> x.isInexactNumber(), false)) {
        return engine.evalN(result);
      }
      return result;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * Replace the terms <code>a(n+dn, k+dk)</code> of the equation by dummy symbols.
   *
   * @return {@link F#NIL} if the equation has another term of <code>head</code> or none
   */
  private static IExpr replaceTerms2(IExpr equation, IExpr head, IExpr n, IExpr k,
      List<Term2> terms, EvalEngine engine) {
    Map<IExpr, Term2> seen = new HashMap<IExpr, Term2>();
    boolean[] valid = new boolean[] {true};
    IExpr result = F.subst(equation, x -> {
      if (!x.isAST(head, 3)) {
        return F.NIL;
      }
      Term2 term = seen.get(x);
      if (term == null) {
        int dn = x.first().isFree(n) ? Integer.MIN_VALUE
            : engine.evaluate(F.Subtract(x.first(), n)).toIntDefault();
        int dk = x.second().isFree(k) ? Integer.MIN_VALUE
            : engine.evaluate(F.Subtract(x.second(), k)).toIntDefault();
        if (!F.isPresent(dn) || !F.isPresent(dk)) {
          valid[0] = false;
          return F.NIL;
        }
        term = new Term2(dn, dk);
        seen.put(x, term);
        terms.add(term);
      }
      return term.dummy;
    });
    return valid[0] && !terms.isEmpty() ? result : F.NIL;
  }

  /**
   * Add the condition <code>a(r, k)==f(k)</code> on a row, <code>a(n, c)==g(n)</code> on a column
   * or <code>a(r, c)==v</code> on a cell, with the term on either side.
   *
   * @return <code>false</code> if the equation has another form
   */
  private static boolean addCondition(IExpr equation, IExpr head, IExpr n, IExpr k,
      Map<Integer, IExpr> rows, Map<Integer, IExpr> columns, Map<Long, IExpr> cells) {
    for (int side = 1; side <= 2; side++) {
      IExpr term = equation.getAt(side);
      IExpr value = equation.getAt(3 - side);
      if (!term.isAST(head, 3) || !value.isFree(head)) {
        continue;
      }
      int row = term.first().toIntDefault();
      int column = term.second().toIntDefault();
      if (F.isPresent(row) && F.isPresent(column)) {
        cells.put(cell(row, column), value);
      } else if (F.isPresent(row) && term.second().equals(k) && value.isFree(n)) {
        rows.put(row, value);
      } else if (F.isPresent(column) && term.first().equals(n) && value.isFree(k)) {
        columns.put(column, value);
      } else {
        return false;
      }
      return true;
    }
    return false;
  }

  /**
   * The value of the cell <code>(row, column)</code> from the recurrence.
   *
   * @return {@link F#NIL} if the equation has no solution for the cell
   */
  private static IExpr stepTwoIndex(IExpr recurrence, List<Term2> terms, Term2 top, int row,
      int column, IExpr n, IExpr k, Map<Long, IExpr> values, EvalEngine engine) {
    Map<IExpr, IExpr> substitution = new HashMap<IExpr, IExpr>();
    substitution.put(n, F.ZZ(row - top.dn));
    substitution.put(k, F.ZZ(column - top.dk));
    for (Term2 term : terms) {
      if (term != top) {
        substitution.put(term.dummy,
            values.get(cell((long) row + term.dn - top.dn, (long) column + term.dk - top.dk)));
      }
    }
    IExpr equation = F.subst(recurrence, substitution);
    if (equation.first().equals(top.dummy) && equation.second().isFree(top.dummy)) {
      return equation.second();
    }
    if (equation.second().equals(top.dummy) && equation.first().isFree(top.dummy)) {
      return equation.first();
    }
    IExpr solution = engine.evaluate(F.SolveDistinct(engine.evaluate(equation), top.dummy));
    if (!solution.isListOfLists() || solution.argSize() < 1
        || !solution.first().first().isRuleAST()) {
      return F.NIL;
    }
    return solution.first().first().second();
  }

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    final IExpr evaluatedEquations = engine.evaluateNIL(ast.arg1());
    if (evaluatedEquations.isPresent()) {
      // the equations are evaluated first: a table which can't be computed shows them evaluated
      return ast.setAtCopy(1, evaluatedEquations);
    }
    final IExpr arg1 = ast.arg1();
    IAST equations;
    if (arg1.isList() || arg1.isAnd()) {
      equations = (IAST) arg1;
    } else {
      equations = F.List(arg1);
    }
    equations = withoutEquationChains(equations);
    IExpr function = ast.arg2();
    if (!ast.arg3().isList()) {
      return F.NIL;
    }
    IExpr dependent = F.NIL;
    int iteratorEnd = ast.size();
    if (ast.last().isRuleAST()) {
      if (!ast.last().first().equals(S.DependentVariables)) {
        return F.NIL;
      }
      dependent = engine.evaluate(ast.last().second()).makeList();
      iteratorEnd--;
    }
    if (iteratorEnd == 5) {
      return twoIndexTable(equations, function, ast.arg3(), ast.arg4(), engine);
    }
    if (iteratorEnd != 4) {
      return F.NIL;
    }
    IAST iterator = (IAST) ast.arg3();
    if (iterator.argSize() < 2 || iterator.argSize() > 3) {
      return F.NIL;
    }
    final IExpr n = iterator.arg1();
    if (!n.isSymbol()) {
      return F.NIL;
    }
    // the heads a, or a(n) with the iterator variable n
    IAST functions = function.isList() ? (IAST) function : F.List(function);
    IASTAppendable heads = F.ListAlloc(functions.argSize());
    for (IExpr f : functions) {
      if (f.isSymbol()) {
        heads.append(f);
      } else if (f.isAST1() && f.head().isSymbol() && f.first().equals(n)) {
        heads.append(f.head());
      } else {
        return F.NIL;
      }
    }
    if (heads.isEmpty()) {
      return F.NIL;
    }
    // the table shows the first columnCount heads, the others only take part in the recurrence
    final int columnCount = heads.argSize();
    if (dependent.isPresent()) {
      for (IExpr variable : (IAST) dependent) {
        if (!variable.isSymbol()) {
          return F.NIL;
        }
        if (!heads.contains(variable)) {
          heads.append(variable);
        }
      }
    }
    final int headCount = heads.argSize();
    final int nMin = iterator.isAST2() ? 1 : engine.evaluate(iterator.arg2()).toIntDefault();
    final int nMax = engine.evaluate(iterator.last()).toIntDefault();
    if (nMin == Integer.MIN_VALUE || nMax == Integer.MIN_VALUE) {
      return F.NIL;
    }
    if (nMax < nMin) {
      return F.CEmptyList;
    }

    List<Recurrence> recurrences = new ArrayList<Recurrence>();
    List<IExpr> conditions = new ArrayList<IExpr>();
    for (int i = 1; i < equations.size(); i++) {
      IExpr equation = equations.get(i);
      if (!equation.isEqual() || !equation.isAST2()) {
        return F.NIL;
      }
      if (equation.isFree(n)) {
        conditions.add(equation);
      } else {
        List<Term> terms = new ArrayList<Term>();
        IExpr replaced = replaceTerms(equation, heads, n, terms, engine);
        if (replaced.isNIL() || terms.isEmpty()) {
          return F.NIL;
        }
        recurrences.add(new Recurrence(replaced, terms));
      }
    }
    if (recurrences.size() != headCount) {
      return F.NIL;
    }
    boolean[] assigned = new boolean[headCount];
    for (Recurrence recurrence : recurrences) {
      if (!assignHead(recurrence, assigned)) {
        return jointTable(recurrences, conditions, heads, n, columnCount, function.isList(), arg1,
            nMin, nMax, engine);
      }
    }
    // the order of a head: its shift in its own recurrence minus its smallest shift anywhere
    Recurrence[] byHead = new Recurrence[headCount];
    int[] order = new int[headCount];
    int totalOrder = 0;
    for (Recurrence recurrence : recurrences) {
      byHead[recurrence.head] = recurrence;
    }
    for (int h = 0; h < headCount; h++) {
      int min = byHead[h].top;
      for (Recurrence recurrence : recurrences) {
        for (Term term : recurrence.terms) {
          if (term.relative && term.head == h) {
            min = Math.min(min, term.k);
          }
        }
      }
      order[h] = byHead[h].top - min;
      totalOrder += order[h];
    }
    if (conditions.size() != totalOrder && hasAlgebraicConstraint(recurrences)) {
      IExpr joint = jointTable(recurrences, conditions, heads, n, columnCount, function.isList(),
          arg1, nMin, nMax, engine);
      if (joint.isPresent()) {
        return joint;
      }
    }
    if (conditions.size() != totalOrder) {
      // The number of constraints or initial conditions given, `1`, should be the same as the
      // total order of the system, `2`.
      Errors.printMessage(S.RecurrenceTable, "rtnc",
          F.list(F.ZZ(conditions.size()), F.ZZ(totalOrder)), engine);
      if (conditions.size() < totalOrder) {
        return F.NIL;
      }
      // more conditions than needed: the table is still computed if the recurrence agrees with
      // the conditions on later indices
    }
    final boolean overdetermined = conditions.size() > totalOrder;

    try {
      List<Map<Integer, IExpr>> values = initialValues(conditions, heads, engine);
      if (values == null) {
        return F.NIL;
      }
      int[] next = new int[headCount];
      for (int h = 0; h < headCount; h++) {
        int start = nMin;
        if (order[h] > 0) {
          start = Integer.MAX_VALUE;
          for (Integer index : values.get(h).keySet()) {
            start = Math.min(start, index);
          }
          for (int i = 0; i < order[h]; i++) {
            if (start == Integer.MAX_VALUE || !values.get(h).containsKey(start + i)) {
              // not enough initial conditions
              return F.NIL;
            }
          }
        }
        if (nMin < start) {
          // the values before the initial ones
          if (headCount > 1 || (long) start - nMin > MAX_VALUES
              || !stepBack(byHead[h], h, start - 1, nMin, n, values, engine)) {
            return F.NIL;
          }
        }
        if ((long) nMax - start > MAX_VALUES) {
          return F.NIL;
        }
        next[h] = start + order[h];
      }
      // step the heads in turn as far as the values of the others reach
      boolean progress = true;
      while (progress) {
        progress = false;
        for (int h = 0; h < headCount; h++) {
          Map<Integer, IExpr> headValues = values.get(h);
          while (next[h] <= nMax) {
            engine.checkTimeLimit();
            if (!headValues.containsKey(next[h])) {
              IExpr value = step(byHead[h], next[h], n, values, engine);
              if (value.isNIL()) {
                break;
              }
              headValues.put(next[h], value);
            } else if (overdetermined) {
              IExpr value = step(byHead[h], next[h], n, values, engine);
              if (value.isNIL()) {
                break;
              }
              IExpr difference = engine.evaluate(F.Subtract(value, headValues.get(next[h])));
              if (!difference.isZero() && !S.PossibleZeroQ.ofQ(engine, difference)) {
                // a condition contradicts the recurrence
                return F.NIL;
              }
            }
            next[h]++;
            progress = true;
          }
        }
      }
      IExpr result = table(values, columnCount, function.isList(), arg1, nMin, nMax, engine);
      if (result.isPresent()) {
        return result;
      }
      // the recurrences determine the heads only together
      return jointTable(recurrences, conditions, heads, n, columnCount, function.isList(), arg1,
          nMin, nMax, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * Whether a recurrence relates the heads at one index only, as <code>y(n) + 2*z(n) == 1</code>:
   * such a constraint doesn't add to the order, the initial conditions of all heads then exceed
   * it.
   */
  private static boolean hasAlgebraicConstraint(List<Recurrence> recurrences) {
    for (Recurrence recurrence : recurrences) {
      int shift = Integer.MIN_VALUE;
      boolean single = true;
      for (Term term : recurrence.terms) {
        if (term.relative) {
          if (shift != Integer.MIN_VALUE && shift != term.k) {
            single = false;
          }
          shift = term.k;
        }
      }
      if (single && shift != Integer.MIN_VALUE) {
        return true;
      }
    }
    return false;
  }

  /**
   * The rows <code>nMin..nMax</code> of the first <code>columnCount</code> heads.
   *
   * @return {@link F#NIL} if a value is missing
   */
  private static IExpr table(List<Map<Integer, IExpr>> values, int columnCount, boolean rows,
      IExpr equations, int nMin, int nMax, EvalEngine engine) {
    IASTAppendable result = F.ListAlloc(nMax - nMin + 1);
    for (int index = nMin; index <= nMax; index++) {
      IASTAppendable row = F.ListAlloc(columnCount);
      for (int h = 0; h < columnCount; h++) {
        IExpr value = values.get(h).get(index);
        if (value == null) {
          return F.NIL;
        }
        row.append(value);
      }
      result.append(rows ? row : row.arg1());
    }
    if (!equations.isFree(x -> x.isInexactNumber(), false)) {
      // inexact coefficients or initial values give inexact table entries
      return engine.evalN(result);
    }
    return result;
  }

  /**
   * A system whose recurrences don't each determine one head, as an algebraic constraint
   * <code>y(n) + 2*z(n) == 1</code> beside <code>y(n+1) + z(n+1) == y(n) - 3*z(n) + 7</code>: the
   * values of all heads at the next index are solved from all recurrences together. Every
   * recurrence is taken at its largest shift; the initial conditions give the values of all heads
   * up to the first index.
   *
   * @return {@link F#NIL} if the system can't be stepped this way
   */
  private static IExpr jointTable(List<Recurrence> recurrences, List<IExpr> conditions,
      IAST heads, IExpr n, int columnCount, boolean rows, IExpr equations, int nMin, int nMax,
      EvalEngine engine) {
    final int headCount = heads.argSize();
    try {
      List<Map<Integer, IExpr>> values = initialValues(conditions, heads, engine);
      if (values == null) {
        return F.NIL;
      }
      // the first index where no head has a value; every head is known from nMin to there
      int start = Integer.MIN_VALUE;
      for (Integer index : values.get(0).keySet()) {
        start = Math.max(start, index + 1);
      }
      if (start == Integer.MIN_VALUE || (long) nMax - nMin > MAX_VALUES) {
        return F.NIL;
      }
      for (int h = 0; h < headCount; h++) {
        for (int index = Math.min(nMin, start - 1); index < start; index++) {
          if (!values.get(h).containsKey(index)) {
            return F.NIL;
          }
        }
      }
      int[] tops = new int[recurrences.size()];
      for (int r = 0; r < tops.length; r++) {
        tops[r] = Integer.MIN_VALUE;
        for (Term term : recurrences.get(r).terms) {
          if (term.relative) {
            tops[r] = Math.max(tops[r], term.k);
          }
        }
      }
      ISymbol[] unknowns = new ISymbol[headCount];
      IASTAppendable unknownList = F.ListAlloc(headCount);
      for (int h = 0; h < headCount; h++) {
        unknowns[h] = F.Dummy("u" + h);
        unknownList.append(unknowns[h]);
      }
      for (int index = start; index <= nMax; index++) {
        engine.checkTimeLimit();
        IASTAppendable system = F.ListAlloc(recurrences.size());
        for (int r = 0; r < tops.length; r++) {
          Recurrence recurrence = recurrences.get(r);
          int nValue = index - tops[r];
          Map<IExpr, IExpr> substitution = new HashMap<IExpr, IExpr>();
          substitution.put(n, F.ZZ(nValue));
          for (Term term : recurrence.terms) {
            int j = term.index(nValue);
            if (j == index) {
              substitution.put(term.dummy, unknowns[term.head]);
            } else {
              IExpr value = values.get(term.head).get(j);
              if (value == null) {
                return F.NIL;
              }
              substitution.put(term.dummy, value);
            }
          }
          system.append(F.subst(recurrence.equation, substitution));
        }
        IExpr solution = engine.evaluate(F.SolveDistinct(system, unknownList));
        if (!solution.isListOfLists() || solution.argSize() < 1
            || solution.first().argSize() != headCount) {
          return F.NIL;
        }
        IExpr rules = solution.first();
        for (int h = 0; h < headCount; h++) {
          IExpr value = engine.evaluate(F.subst(unknowns[h], (IAST) rules));
          if (!value.isFree(x -> x.isSymbol() && unknownList.contains(x), true)) {
            return F.NIL;
          }
          values.get(h).put(index, value);
        }
      }
      return table(values, columnCount, rows, equations, nMin, nMax, engine);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_3_5;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
  }
}
