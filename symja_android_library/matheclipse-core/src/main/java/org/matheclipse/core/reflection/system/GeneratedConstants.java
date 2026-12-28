package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The numbers <code>k</code> of the constants <code>C(k)</code> which {@link S#Solve} and
 * {@link S#Reduce} generate for a family of solutions like
 * <code>x-&gt;Pi/6+2*Pi*C(1)</code>.
 *
 * <p>
 * The families of two unknowns are independent of each other, so each of them needs a constant of
 * its own: <code>Sin(x)==0&amp;&amp;Sin(y)==0</code> has the solutions
 * <code>x-&gt;Pi*C(1), y-&gt;Pi*C(2)</code>. All branches of one unknown share its constants. A
 * constant of the problem itself, <code>C(1)</code> in <code>E^x==C(1)</code>, is never generated.
 *
 * <p>
 * The solvers take the numbers from the counter of the {@link EvalEngine} and set it back, as they
 * build one family at a time and don't know what else is solved. While a call is solved each
 * unknown therefore has its own block of large numbers, see {@link #forUnknown}, and at the end
 * {@link #solve} gives the constants of the result the smallest numbers which are free, in the
 * order of the unknowns.
 */
final class GeneratedConstants {

  /** The first number of the blocks; a smaller one comes from the problem. */
  private static final int FIRST = 1 << 20;

  /** The count of numbers in the block of one unknown. */
  private static final int BLOCK = 1 << 10;

  /** The numbering of the outermost call which is solved on this thread. */
  private static final ThreadLocal<GeneratedConstants> ACTIVE =
      new ThreadLocal<GeneratedConstants>();

  /** The first number of the block of each unknown. */
  private final Map<IExpr, Integer> blocks = new HashMap<IExpr, Integer>();

  private GeneratedConstants() {}

  /**
   * Solve a problem, and number the constants which are generated for its solutions.
   *
   * @param problem the equations and inequalities
   * @param unknowns the variable or the list of variables to solve for
   * @param head the value of the option {@link S#GeneratedParameters}: the head of the generated
   *        constants, {@link S#C} by default
   * @param engine the evaluation engine
   * @param solver gives the solutions
   */
  static IExpr solve(IExpr problem, IExpr unknowns, IExpr head, EvalEngine engine,
      Supplier<IExpr> solver) {
    if (ACTIVE.get() != null) {
      // a part of a problem; the outermost call numbers the constants
      final IAST variables = unknowns.makeList();
      return variables.isAST1() ? forUnknown(variables.arg1(), problem, engine, solver)
          : solver.get();
    }
    final IAST variables = unknowns.isPresent() ? unknowns.makeList() : F.CEmptyList;
    final TreeSet<Integer> used = new TreeSet<Integer>();
    collect(problem, head, used);
    collect(variables, head, used);
    // the constants C(k) of the problem don't take a number k(1) from another head
    final TreeSet<Integer> given = new TreeSet<Integer>();
    if (head != S.C) {
      collect(problem, S.C, given);
      collect(variables, S.C, given);
    } else if (used.isEmpty() && variables.isAST1()) {
      // one unknown and no constants: the solvers number the constants of a single family
      return solver.get();
    }
    final int counter = engine.getConstantCounter();
    final GeneratedConstants numbering = new GeneratedConstants();
    final IExpr solutions;
    ACTIVE.set(numbering);
    try {
      engine.setConstantCounter(FIRST);
      solutions = variables.isAST1()
          ? forUnknown(variables.arg1(), problem, engine, solver)
          : solver.get();
    } finally {
      engine.setConstantCounter(counter);
      ACTIVE.remove();
    }
    return numbering.renumber(solutions, variables, head, used, given, counter, engine);
  }

  /**
   * Whether the constant <code>C(k)</code>, which appears while a problem is solved, was generated
   * for its solutions and stands for an integer. A constant of the problem itself is any number.
   */
  static boolean isGenerated(IExpr constant) {
    // without a numbering the problem has no constants
    return ACTIVE.get() == null || constant.first().toIntDefault() >= FIRST;
  }

  /**
   * Solve an equation for one unknown, with the constants of the block of this unknown.
   *
   * @param unknown the variable to solve for
   * @param equation the equation, whose constants aren't generated again
   */
  static <T> T forUnknown(IExpr unknown, IExpr equation, EvalEngine engine, Supplier<T> solver) {
    final GeneratedConstants numbering = ACTIVE.get();
    if (numbering == null) {
      return solver.get();
    }
    final int counter = engine.getConstantCounter();
    final int block = numbering.blocks.computeIfAbsent(unknown,
        x -> FIRST + BLOCK * (numbering.blocks.size() + 1));
    int start = counter >= block && counter < block + BLOCK ? counter : block;
    final TreeSet<Integer> used = new TreeSet<Integer>();
    collect(equation, S.C, used);
    final Integer last = used.lower(block + BLOCK);
    if (last != null && last >= start) {
      start = last + 1;
    }
    engine.setConstantCounter(start);
    try {
      return solver.get();
    } finally {
      engine.setConstantCounter(counter);
    }
  }

  /**
   * Solve a differential or recurrence equation which has constants <code>C(k)</code> of its own.
   * The solvers number the constants of a solution from <code>C(1)</code> on, so the given ones are
   * replaced by symbols meanwhile, and the generated constants get the numbers after the largest
   * given one.
   *
   * <p>
   * A value <code>C(1)</code> of an unknown function <code>C</code> isn't a constant. The assumptions
   * about a given constant hold for its symbol.
   *
   * @param problem the call, whose constants may be anywhere in its arguments
   * @param head the head of the generated constants
   * @param solver gives the solution of the call it gets
   */
  static IExpr solveWithGiven(IAST problem, IExpr head, EvalEngine engine,
      Function<IAST, IExpr> solver) {
    final TreeSet<Integer> given = new TreeSet<Integer>();
    if (!isUnknownFunction(S.C, problem)) {
      collect(problem, S.C, given);
    }
    final TreeSet<Integer> used = head == S.C ? given : new TreeSet<Integer>();
    if (head != S.C && !isUnknownFunction(head, problem)) {
      collect(problem, head, used);
    }
    if (given.isEmpty() && used.isEmpty()) {
      return solver.apply(problem);
    }
    final Map<IExpr, IExpr> symbols = new HashMap<IExpr, IExpr>();
    final Map<IExpr, IExpr> constants = new HashMap<IExpr, IExpr>();
    for (int number : given) {
      addSymbol(F.C(number), symbols, constants);
    }
    if (head != S.C) {
      for (int number : used) {
        addSymbol(F.unaryAST1(head, F.ZZ(number)), symbols, constants);
      }
    }
    final IExpr solution = withAssumptions(symbols, engine,
        () -> solver.apply((IAST) replaceAll(problem, symbols)));
    if (solution.isNIL()) {
      return solution;
    }
    final TreeSet<Integer> generated = new TreeSet<Integer>();
    collect(solution, head, generated);
    int next = used.isEmpty() ? 1 : used.last() + 1;
    for (int number : generated) {
      constants.put(F.unaryAST1(head, F.ZZ(number)), F.unaryAST1(head, F.ZZ(next)));
      next++;
    }
    return engine.evaluate(replaceAll(solution, constants));
  }

  /**
   * Whether the equations of a call are to be solved for the function <code>head</code>, not only
   * for constants like <code>C(1)</code>.
   */
  private static boolean isUnknownFunction(IExpr head, IAST problem) {
    return (problem.argSize() >= 2
        && problem.arg2().has(x -> x.equals(head) || (x.isAST() && x.head().equals(head)
            && !(x.isAST1() && x.first().toIntDefault() > 0)), false))
        || problem.has(x -> x.isAST1() && x.head().isAST(S.Derivative) && x.first().equals(head),
            true);
  }

  /** Runs <code>solver</code> with the assumptions about the replaced constants. */
  private static IExpr withAssumptions(Map<IExpr, IExpr> symbols, EvalEngine engine,
      Supplier<IExpr> solver) {
    final IExpr global = S.$Assumptions.assignedValue();
    if (global == null || !global.has(symbols::containsKey, true)) {
      return solver.get();
    }
    try {
      S.$Assumptions.assignValue(engine.evaluate(replaceAll(global, symbols)));
      return solver.get();
    } finally {
      S.$Assumptions.assignValue(global);
    }
  }

  private static void addSymbol(IExpr constant, Map<IExpr, IExpr> symbols,
      Map<IExpr, IExpr> constants) {
    final IExpr symbol = F.Dummy(EvalEngine.uniqueOrderedName("c$"));
    symbols.put(constant, symbol);
    constants.put(symbol, constant);
  }

  /** Replaces every key of <code>replacements</code> in <code>expr</code> by its value. */
  static IExpr replaceAll(IExpr expr, Map<IExpr, IExpr> replacements) {
    return F.subst(expr, x -> {
      final IExpr replacement = replacements.get(x);
      return replacement == null ? F.NIL : replacement;
    });
  }

  /** Adds the numbers <code>k</code> of all <code>head(k)</code> in <code>expr</code>. */
  private static void collect(IExpr expr, IExpr head, TreeSet<Integer> numbers) {
    if (expr.isAST()) {
      final IAST ast = (IAST) expr;
      if (ast.isAST1() && ast.head().equals(head)) {
        final int number = ast.arg1().toIntDefault();
        if (number > 0) {
          numbers.add(number);
          return;
        }
      }
      collect(ast.head(), head, numbers);
      ast.forEach(x -> collect(x, head, numbers));
    }
  }

  /**
   * Gives the generated constants of <code>solutions</code> the smallest numbers from
   * <code>counter</code> on which aren't in <code>used</code>.
   *
   * @param given the numbers of the constants <code>C(k)</code> of the problem, if the generated ones
   *        have another head
   */
  private IExpr renumber(IExpr solutions, IAST variables, IExpr head, TreeSet<Integer> used,
      TreeSet<Integer> given, int counter, EvalEngine engine) {
    if (solutions.isNIL()) {
      return solutions;
    }
    final TreeSet<Integer> numbers = new TreeSet<Integer>();
    collect(solutions, S.C, numbers);
    if (head == S.C) {
      // the solutions over the integers number their constants on their own
      used.addAll(numbers.headSet(FIRST));
      numbers.headSet(FIRST).clear();
    } else {
      numbers.removeAll(given);
    }
    if (numbers.isEmpty()) {
      return solutions;
    }
    final Map<IExpr, IExpr> constants = new HashMap<IExpr, IExpr>();
    int next = counter;
    for (int number : inOrderOfUnknowns(numbers, solutions, variables)) {
      while (used.contains(next)) {
        next++;
      }
      constants.put(F.C(number), F.unaryAST1(head, F.ZZ(next)));
      next++;
    }
    return engine.evaluate(replaceAll(solutions, constants));
  }

  /**
   * The <code>numbers</code> in the order of the <code>variables</code> in whose values they
   * appear, or whose blocks they are from.
   */
  private List<Integer> inOrderOfUnknowns(TreeSet<Integer> numbers, IExpr solutions,
      IAST variables) {
    final TreeSet<Integer> rest = new TreeSet<Integer>(numbers);
    final List<Integer> result = new ArrayList<Integer>(numbers.size());
    for (IExpr variable : variables) {
      final TreeSet<Integer> own = new TreeSet<Integer>();
      collectValues(solutions, variable, own);
      final Integer block = blocks.get(variable);
      if (block != null) {
        own.addAll(numbers.subSet(block, block + BLOCK));
      }
      own.retainAll(rest);
      result.addAll(own);
      rest.removeAll(own);
    }
    result.addAll(rest);
    return result;
  }

  /** Adds the numbers of the constants in all values of the rules for <code>variable</code>. */
  private static void collectValues(IExpr solutions, IExpr variable, TreeSet<Integer> numbers) {
    if (solutions.isRuleAST() && solutions.first().equals(variable)) {
      collect(solutions.second(), S.C, numbers);
    } else if (solutions.isList()) {
      ((IAST) solutions).forEach(x -> collectValues(x, variable, numbers));
    }
  }
}
