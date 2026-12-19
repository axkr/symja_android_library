package org.matheclipse.core.reduce;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.system.ExprEvaluatorTestCase;
import org.matheclipse.core.system.TestTags;

/**
 * Compares {@link ModularSystemSolver} with the enumeration of every residue tuple, for random
 * polynomial systems modulo primes, prime powers and composite numbers. A declined system is
 * counted, a wrong or incomplete answer fails the test.
 */
public class ModularSystemSolverTest extends ExprEvaluatorTestCase {

  private static final int[] MODULI = {2, 3, 5, 7, 11, 13, 17, 4, 8, 9, 16, 25, 27, 6, 10, 12, 15,
      21, 30, 35};

  @Test
  @Tag(TestTags.SLOW)
  public void testRandomSystemsTwoVariables() {
    checkRandomSystems(new Random(20261212L), F.list(F.x, F.y), 150, 0.8);
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRandomSystemsThreeVariables() {
    checkRandomSystems(new Random(1212L), F.list(F.x, F.y, F.z), 120, 0.6);
  }

  /** The Reduce form: parameters C(k) for the free variables, the inequations kept. */
  @Test
  public void testRandomSystemsReduceForm() {
    checkRandomSystems(new Random(121226L), F.list(F.x, F.y), 150, 0.8, true);
  }

  private void checkRandomSystems(Random random, IAST variables, int cases,
      double decidedFraction) {
    checkRandomSystems(random, variables, cases, decidedFraction, false);
  }

  private void checkRandomSystems(Random random, IAST variables, int cases,
      double decidedFraction, boolean reduceForm) {
    EvalEngine engine = EvalEngine.get();
    int decided = 0;
    for (int c = 0; c < cases; c++) {
      int m = MODULI[random.nextInt(MODULI.length)];
      if (variables.argSize() == 3 && m > 17) {
        m = MODULI[random.nextInt(7)];
      }
      int equations = 1 + random.nextInt(variables.argSize());
      IASTAppendable numerators = F.ListAlloc(equations);
      for (int i = 0; i < equations; i++) {
        numerators.append(randomPolynomial(random, variables, engine));
      }
      IAST nonzero = random.nextInt(4) == 0
          ? F.list(randomPolynomial(random, variables, engine))
          : F.CEmptyList;
      IAST denominators = F.mapRange(1, numerators.size(), i -> F.C1);
      ModularSystemSolver.Solution solution = ModularSystemSolver.solve(numerators, denominators,
          nonzero, variables, F.ZZ(m), reduceForm, engine);
      if (solution == null) {
        continue;
      }
      decided++;
      TreeSet<String> expected = bruteForce(numerators, nonzero, variables, m, engine);
      TreeSet<String> actual = reduceForm ? expandReduceForm(solution, variables, m, engine)
          : expand(solution, variables, m, engine);
      assertEquals(expected, actual,
          "modulus " + m + " equations " + numerators + " nonzero " + nonzero);
    }
    assertTrue(decided >= decidedFraction * cases, "decided " + decided + " of " + cases);
  }

  private static IExpr randomPolynomial(Random random, IAST variables, EvalEngine engine) {
    int terms = 1 + random.nextInt(4);
    IASTAppendable sum = F.PlusAlloc(terms);
    for (int t = 0; t < terms; t++) {
      IASTAppendable term = F.TimesAlloc(variables.argSize() + 1);
      term.append(F.ZZ(random.nextInt(7) - 3));
      for (IExpr variable : variables) {
        term.append(F.Power(variable, F.ZZ(random.nextInt(3))));
      }
      sum.append(term);
    }
    sum.append(F.ZZ(random.nextInt(5) - 2));
    return engine.evaluate(F.Expand(sum));
  }

  private static TreeSet<String> bruteForce(IAST numerators, IAST nonzero, IAST variables, int m,
      EvalEngine engine) {
    TreeSet<String> result = new TreeSet<String>();
    int n = variables.argSize();
    int[] residues = new int[n];
    while (true) {
      IASTAppendable rules = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        rules.append(F.Rule(variables.get(i + 1), F.ZZ(residues[i])));
      }
      if (numerators.forAll(p -> isZero(p, rules, m, engine))
          && nonzero.forAll(q -> !isZero(q, rules, m, engine))) {
        result.add(key(residues));
      }
      int i = n - 1;
      while (i >= 0 && ++residues[i] == m) {
        residues[i--] = 0;
      }
      if (i < 0) {
        return result;
      }
    }
  }

  private static boolean isZero(IExpr p, IAST rules, int m, EvalEngine engine) {
    return engine.evaluate(F.Mod(F.subst(p, rules), F.ZZ(m))).isZero();
  }

  /** Every point of the solution, the free variables of a branch running over all residues. */
  private static TreeSet<String> expand(ModularSystemSolver.Solution solution, IAST variables,
      int m, EvalEngine engine) {
    TreeSet<String> result = new TreeSet<String>();
    int n = variables.argSize();
    for (IExpr branchExpr : solution.branches()) {
      IAST branch = (IAST) branchExpr;
      List<Integer> free = new ArrayList<Integer>();
      for (int i = 1; i <= n; i++) {
        IExpr variable = variables.get(i);
        if (!branch.exists(rule -> rule.first().equals(variable))) {
          free.add(i);
        }
      }
      int[] values = new int[free.size()];
      while (true) {
        IASTAppendable rules = F.ListAlloc(free.size());
        for (int j = 0; j < values.length; j++) {
          rules.append(F.Rule(variables.get(free.get(j)), F.ZZ(values[j])));
        }
        int[] point = new int[n];
        for (int j = 0; j < values.length; j++) {
          point[free.get(j) - 1] = values[j];
        }
        for (IExpr rule : branch) {
          IExpr value = engine.evaluate(F.Mod(F.subst(rule.second(), rules), F.ZZ(m)));
          point[variables.indexOf(rule.first()) - 1] =
              ((IInteger) value).toBigNumerator().intValueExact();
        }
        result.add(key(point));
        int j = values.length - 1;
        while (j >= 0 && ++values[j] == m) {
          values[j--] = 0;
        }
        if (j < 0) {
          break;
        }
      }
    }
    return result;
  }

  /**
   * Every point of a solution in the Reduce form: the parameters <code>C(k)</code> of a branch run
   * over all residues, and a point is kept if the inequations of the branch hold.
   */
  private static TreeSet<String> expandReduceForm(ModularSystemSolver.Solution solution,
      IAST variables, int m, EvalEngine engine) {
    TreeSet<String> result = new TreeSet<String>();
    int n = variables.argSize();
    for (IExpr branchExpr : solution.branches()) {
      IAST branch = (IAST) branchExpr;
      List<IExpr> parameters = new ArrayList<IExpr>();
      for (IExpr entry : branch) {
        entry.isFree(x -> {
          if (x.isAST(S.C, 2) && !parameters.contains(x)) {
            parameters.add(x);
          }
          return false;
        }, true);
      }
      int[] values = new int[parameters.size()];
      while (true) {
        IASTAppendable rules = F.ListAlloc(parameters.size());
        for (int j = 0; j < values.length; j++) {
          rules.append(F.Rule(parameters.get(j), F.ZZ(values[j])));
        }
        int[] point = new int[n];
        IASTAppendable pointRules = F.ListAlloc(n);
        for (IExpr entry : branch) {
          if (entry.isRuleAST()) {
            IExpr value = engine.evaluate(F.Mod(F.subst(entry.second(), rules), F.ZZ(m)));
            point[variables.indexOf(entry.first()) - 1] =
                ((IInteger) value).toBigNumerator().intValueExact();
            pointRules.append(F.Rule(entry.first(), value));
          }
        }
        assertEquals(n, pointRules.argSize(), "a rule per variable in " + branch);
        boolean holds = true;
        for (IExpr entry : branch) {
          if (entry.isAST(S.Unequal, 3)) {
            holds &= !isZero(F.Subtract(entry.first(), entry.second()), pointRules, m, engine);
          }
        }
        if (holds) {
          result.add(key(point));
        }
        int j = values.length - 1;
        while (j >= 0 && ++values[j] == m) {
          values[j--] = 0;
        }
        if (j < 0) {
          break;
        }
      }
    }
    return result;
  }

  private static String key(int[] point) {
    StringBuilder buf = new StringBuilder();
    for (int value : point) {
      buf.append(BigInteger.valueOf(value)).append(',');
    }
    return buf.toString();
  }
}
