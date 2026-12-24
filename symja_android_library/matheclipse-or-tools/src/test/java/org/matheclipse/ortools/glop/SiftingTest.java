package org.matheclipse.ortools.glop;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.ortools.lpdata.ConstraintStatus;
import org.matheclipse.ortools.lpdata.LinearProgram;
import org.matheclipse.ortools.lpdata.LpTypes;
import org.matheclipse.ortools.lpdata.SparseColumn;
import org.matheclipse.ortools.lpdata.VariableStatus;
import org.matheclipse.ortools.util.TimeLimit;

/** Tests of {@link Sifting} on wide linear programs, compared with the full simplex. */
@SuppressFBWarnings(value = "DMI_RANDOM_USED_ONLY_ONCE",
    justification = "seeded generator per test case")
public class SiftingTest {

  private static final double INF = LpTypes.INFINITY;

  private static GlopParameters parameters(GlopParameters.SolverBehavior sifting) {
    return new GlopParameters().setUseSifting(sifting);
  }

  private static Sifting.Result sift(LinearProgram lp, GlopParameters parameters) {
    return Sifting.solve(lp, parameters, TimeLimit.infinite(), new SolverLogger());
  }

  private static Sifting.Result sift(LinearProgram lp) {
    return sift(lp, parameters(GlopParameters.SolverBehavior.ALWAYS_DO));
  }

  /** The status given by the simplex on all columns, and the objective value. */
  private static RevisedSimplex fullSimplex(LinearProgram lp) {
    final RevisedSimplex simplex = new RevisedSimplex();
    simplex.setParameters(parameters(GlopParameters.SolverBehavior.NEVER_DO));
    assertTrue(simplex.solve(lp, TimeLimit.infinite()).ok());
    return simplex;
  }

  /**
   * A sparse random program which is feasible: the rows are placed around the activities of a random
   * point within the bounds.
   */
  private static LinearProgram randomWideLp(Random r, int rows, int cols, boolean boxed) {
    final LinearProgram lp = new LinearProgram();
    final double[] activity = new double[rows];
    for (int i = 0; i < rows; ++i) {
      lp.createNewConstraint();
    }
    final boolean maximize = r.nextBoolean();
    for (int j = 0; j < cols; ++j) {
      final int col = lp.createNewVariable();
      final double lb = r.nextInt(9) - 4;
      final double ub = lb + r.nextInt(6);
      final int kind = boxed ? 0 : r.nextInt(12);
      final double cost = r.nextInt(20) + r.nextDouble();
      double objective = r.nextInt(4) == 0 ? -cost / 4 : cost;
      if (kind == 1) {
        lp.setVariableBounds(col, lb, INF);
        objective = cost;
      } else if (kind == 2) {
        lp.setVariableBounds(col, -INF, ub);
        objective = -cost;
      } else {
        lp.setVariableBounds(col, lb, ub);
      }
      lp.setObjectiveCoefficient(col, maximize ? -objective : objective);
      final double x = lb + (ub - lb) * r.nextInt(3) / 2.0;
      final int entries = 1 + r.nextInt(4);
      for (int k = 0; k < entries; ++k) {
        final int row = (r.nextInt(rows) / entries) * entries + k;
        if (row < rows) {
          final double value = 1 + r.nextInt(5);
          lp.setCoefficient(row, col, value);
          activity[row] += value * x;
        }
      }
    }
    for (int i = 0; i < rows; ++i) {
      switch (r.nextInt(4)) {
        case 0:
          lp.setConstraintBounds(i, activity[i], activity[i]);
          break;
        case 1:
          lp.setConstraintBounds(i, activity[i] - 2, INF);
          break;
        case 2:
          lp.setConstraintBounds(i, -INF, activity[i] + 3);
          break;
        default:
          lp.setConstraintBounds(i, activity[i] - 1, activity[i] + 1);
          break;
      }
    }
    lp.setMaximizationProblem(maximize);
    lp.setObjectiveOffset(r.nextInt(100));
    lp.cleanUp();
    return lp;
  }

  /** Covers a demand in each row by columns with 3 to 6 entries and a cost near their size. */
  static LinearProgram coveringLp(Random r, int rows, int cols) {
    final LinearProgram lp = new LinearProgram();
    for (int row = 0; row < rows; ++row) {
      lp.createNewConstraint();
      lp.setConstraintBounds(row, 5 + r.nextInt(20), INF);
    }
    for (int j = 0; j < cols; ++j) {
      final int col = lp.createNewVariable();
      lp.setVariableBounds(col, 0.0, INF);
      final int entries = 3 + r.nextInt(4);
      final int step = 1 + r.nextInt(rows / 6);
      int row = r.nextInt(rows);
      for (int k = 0; k < entries; ++k) {
        lp.setCoefficient(row % rows, col, 1 + r.nextInt(3));
        row += step;
      }
      lp.setObjectiveCoefficient(col, entries * (1 + r.nextDouble()));
    }
    lp.cleanUp();
    return lp;
  }

  private static double objective(LinearProgram lp, double[] x) {
    double sum = lp.objectiveOffset();
    for (int col = 0; col < x.length; ++col) {
      sum += lp.objectiveCoefficients()[col] * x[col];
    }
    return lp.objectiveScalingFactor() * sum;
  }

  /** Primal and dual feasibility of an optimal solution on all columns. */
  private static void checkOptimal(String message, LinearProgram lp, Sifting.Result result) {
    final double[] x = result.solution.primalValues;
    final double[] y = result.solution.dualValues;
    final double sign = lp.isMaximizationProblem() ? -1.0 : 1.0;
    final double[] activity = new double[lp.numConstraints()];
    int numBasic = 0;
    for (int col = 0; col < x.length; ++col) {
      final double lb = lp.variableLowerBounds()[col];
      final double ub = lp.variableUpperBounds()[col];
      assertTrue(x[col] >= lb - 1e-6 && x[col] <= ub + 1e-6, message + " bounds of " + col);
      final SparseColumn column = lp.getSparseColumn(col);
      column.addMultipleToDenseVector(x[col], activity);
      final double reducedCost =
          sign * (lp.objectiveCoefficients()[col] - column.scalarProduct(y));
      final VariableStatus status = result.solution.variableStatuses[col];
      if (status == VariableStatus.BASIC) {
        ++numBasic;
        assertEquals(0.0, reducedCost, 1e-5, message + " basic " + col);
      } else if (status == VariableStatus.AT_LOWER_BOUND) {
        assertEquals(lb, x[col], message);
        assertTrue(reducedCost >= -1e-5, message + " at lower bound " + col);
      } else if (status == VariableStatus.AT_UPPER_BOUND) {
        assertEquals(ub, x[col], message);
        assertTrue(reducedCost <= 1e-5, message + " at upper bound " + col);
      }
    }
    for (int row = 0; row < activity.length; ++row) {
      assertTrue(
          activity[row] >= lp.constraintLowerBounds()[row] - 1e-5
              && activity[row] <= lp.constraintUpperBounds()[row] + 1e-5,
          message + " row " + row + ": " + activity[row]);
      if (result.solution.constraintStatuses[row] == ConstraintStatus.BASIC) {
        ++numBasic;
      }
    }
    assertEquals(activity.length, numBasic, message + " size of the basis");
  }

  /**
   * The dual ray combines the rows to one row <code>r.x</code> whose range over the variable bounds
   * does not meet its range over the constraint bounds.
   */
  private static void checkInfeasibilityProof(String message, LinearProgram lp, double[] ray) {
    assertEquals(lp.numConstraints(), ray.length, message);
    double rowMin = 0.0;
    double rowMax = 0.0;
    double norm = 0.0;
    for (int row = 0; row < ray.length; ++row) {
      norm = Math.max(norm, Math.abs(ray[row]));
      if (Math.abs(ray[row]) > 1e-9) {
        final double a = ray[row] * lp.constraintLowerBounds()[row];
        final double b = ray[row] * lp.constraintUpperBounds()[row];
        rowMin += Math.min(a, b);
        rowMax += Math.max(a, b);
      }
    }
    assertTrue(norm > 0.0, message);
    double colMin = 0.0;
    double colMax = 0.0;
    for (int col = 0; col < lp.numVariables(); ++col) {
      final double c = lp.getSparseColumn(col).scalarProduct(ray);
      if (Math.abs(c) > 1e-9) {
        final double a = c * lp.variableLowerBounds()[col];
        final double b = c * lp.variableUpperBounds()[col];
        colMin += Math.min(a, b);
        colMax += Math.max(a, b);
      }
    }
    assertTrue(colMin > rowMax + 1e-7 * norm || colMax < rowMin - 1e-7 * norm,
        message + ": rows " + rowMin + ".." + rowMax + ", columns " + colMin + ".." + colMax);
  }

  @Test
  public void testRandomFeasible() {
    int solved = 0;
    for (int seed = 0; seed < 120; ++seed) {
      final Random r = new Random(seed);
      final int rows = 3 + r.nextInt(25);
      final LinearProgram lp = randomWideLp(r, rows, rows * (15 + r.nextInt(25)), seed % 2 == 0);
      final RevisedSimplex full = fullSimplex(lp);
      final Sifting.Result result = sift(lp);
      if (result.solution == null) {
        continue;
      }
      ++solved;
      final String message = "seed " + seed;
      assertEquals(full.getProblemStatus(), result.solution.status, message);
      if (result.solution.status == ProblemStatus.OPTIMAL) {
        checkOptimal(message, lp, result);
        final double expected = full.getObjectiveValue();
        assertEquals(expected, objective(lp, result.solution.primalValues),
            1e-6 * Math.max(1.0, Math.abs(expected)), message);
      }
    }
    assertTrue(solved >= 100, "solved by sifting: " + solved);
  }

  @Test
  public void testRandomInfeasible() {
    int solved = 0;
    for (int seed = 0; seed < 60; ++seed) {
      final Random r = new Random(1000 + seed);
      final int rows = 3 + r.nextInt(12);
      final LinearProgram lp = randomWideLp(r, rows, rows * 30, true);
      // more than the largest activity of the first row
      double max = 0.0;
      for (int col = 0; col < lp.numVariables(); ++col) {
        max += lp.getSparseColumn(col).lookUpCoefficient(0) * lp.variableUpperBounds()[col];
      }
      lp.setConstraintBounds(0, max + 1.0, seed % 2 == 0 ? INF : max + 2.0);
      final Sifting.Result result = sift(lp);
      if (result.solution == null) {
        continue;
      }
      ++solved;
      final ProblemStatus status = result.solution.status;
      assertTrue(status == ProblemStatus.PRIMAL_INFEASIBLE || status == ProblemStatus.DUAL_UNBOUNDED,
          "seed " + seed + ": " + status);
      checkInfeasibilityProof("seed " + seed, lp, result.dualRay);
    }
    assertTrue(solved >= 10, "solved by sifting: " + solved);
  }

  /** The columns which make the program feasible are the most expensive ones. */
  @Test
  public void testInfeasibleStart() {
    for (boolean maximize : new boolean[] {false, true}) {
      final LinearProgram lp = new LinearProgram();
      final int rows = 4;
      final double sign = maximize ? -1.0 : 1.0;
      for (int row = 0; row < rows; ++row) {
        lp.createNewConstraint();
        lp.setConstraintBounds(row, 7.0, 9.0);
      }
      for (int j = 0; j < 200; ++j) {
        final int col = lp.createNewVariable();
        lp.setVariableBounds(col, 0.0, 0.01);
        lp.setObjectiveCoefficient(col, sign * (450 + j % 7));
        lp.setCoefficient(j % rows, col, 1.0);
        lp.setCoefficient((j + 1) % rows, col, 1.0);
      }
      for (int row = 0; row < rows; ++row) {
        final int col = lp.createNewVariable();
        lp.setVariableBounds(col, 0.0, 10.0);
        lp.setObjectiveCoefficient(col, sign * 1000);
        for (int i = 0; i < rows; ++i) {
          lp.setCoefficient(i, col, i == row ? 2.0 : 1.0);
        }
      }
      lp.setMaximizationProblem(maximize);
      lp.cleanUp();
      final Sifting.Result result = sift(lp);
      assertNotNull(result.solution);
      assertEquals(ProblemStatus.OPTIMAL, result.solution.status);
      checkOptimal("maximize " + maximize, lp, result);
      assertEquals(fullSimplex(lp).getObjectiveValue(),
          objective(lp, result.solution.primalValues), 1e-6);
      assertTrue(result.numIterations > 0);
      assertTrue(result.deterministicTime > 0.0);
    }
  }

  @Test
  public void testUnbounded() {
    final LinearProgram lp = randomWideLp(new Random(5), 6, 240, true);
    final int col = lp.createNewVariable();
    lp.setVariableBounds(col, 2.0, INF);
    lp.setObjectiveCoefficient(col, lp.isMaximizationProblem() ? 1.0 : -1.0);
    lp.cleanUp();
    final Sifting.Result result = sift(lp);
    assertNotNull(result.solution);
    final ProblemStatus status = result.solution.status;
    assertTrue(status == ProblemStatus.PRIMAL_UNBOUNDED || status == ProblemStatus.DUAL_INFEASIBLE,
        String.valueOf(status));
    assertEquals(lp.numVariables(), result.primalRay.length);
    assertTrue(result.primalRay[col] > 0.0);
  }

  @Test
  public void testLargeCancellingShifts() {
    // The shifts of the first two columns cancel to 3; a plain sum of the shifts would lose it.
    final LinearProgram lp = new LinearProgram();
    final int row = lp.createNewConstraint();
    final double[] shifts = {1e16, 3.0, -1e16};
    for (double shift : shifts) {
      final int col = lp.createNewVariable();
      lp.setVariableBounds(col, shift, shift);
      lp.setCoefficient(row, col, 1.0);
    }
    for (int j = 0; j < 20; ++j) {
      final int col = lp.createNewVariable();
      lp.setVariableBounds(col, 0.0, 1.0);
      lp.setObjectiveCoefficient(col, 1.0 + j);
      lp.setCoefficient(row, col, 1.0);
    }
    lp.setConstraintBounds(row, 5.0, 5.0);
    lp.cleanUp();
    final Sifting.Result result = sift(lp);
    assertNotNull(result.solution);
    assertEquals(ProblemStatus.OPTIMAL, result.solution.status);
    assertEquals(3.0, objective(lp, result.solution.primalValues), 1e-9);
  }

  @Test
  public void testDirectedSubtraction() {
    assertEquals(2.0, Sifting.subtractRoundDown(5.0, 3.0));
    assertEquals(2.0, Sifting.subtractRoundUp(5.0, 3.0));
    // 1 - 1e-20 is rounded to 1
    assertEquals(Math.nextDown(1.0), Sifting.subtractRoundDown(1.0, 1e-20));
    assertEquals(1.0, Sifting.subtractRoundUp(1.0, 1e-20));
    assertEquals(1.0, Sifting.subtractRoundDown(1.0, -1e-20));
    assertEquals(Math.nextUp(1.0), Sifting.subtractRoundUp(1.0, -1e-20));
    assertEquals(INF, Sifting.subtractRoundUp(INF, 7.0));
    assertEquals(-INF, Sifting.subtractRoundDown(-INF, 7.0));
  }

  @Test
  public void testKeepBest() {
    final Random r = new Random(42);
    for (int run = 0; run < 200; ++run) {
      final int n = 1 + r.nextInt(60);
      final boolean largestFirst = r.nextBoolean();
      final Sifting.ScoredColumns columns = new Sifting.ScoredColumns();
      final List<double[]> expected = new ArrayList<>();
      for (int i = 0; i < n; ++i) {
        final double score = r.nextInt(12);
        columns.add(i, score);
        expected.add(new double[] {largestFirst ? -score : score, i});
      }
      expected.sort((a, b) -> a[0] != b[0] ? Double.compare(a[0], b[0]) : Double.compare(a[1], b[1]));
      final int k = 1 + r.nextInt(n);
      columns.keepBest(k, largestFirst);
      final int[] actual = columns.sortedColumns();
      assertEquals(k, actual.length);
      final int[] cols = expected.subList(0, k).stream().mapToInt(e -> (int) e[1]).sorted().toArray();
      assertArrayEquals(cols, actual, "run " + run);
    }
  }

  @Test
  public void testShouldUseSifting() {
    final LinearProgram lp = randomWideLp(new Random(1), 10, 400, true);
    final GlopParameters params = new GlopParameters();
    assertEquals(GlopParameters.SolverBehavior.LET_SOLVER_DECIDE, params.getUseSifting());
    assertFalse(Sifting.shouldUseSifting(lp, params));
    params.mergeFromString("sifting_min_rows: 10 sifting_min_columns: 400");
    assertTrue(Sifting.shouldUseSifting(lp, params));
    assertFalse(Sifting.shouldUseSifting(lp, params.copy().setSiftingMinColToRowRatio(41.0)));
    assertFalse(Sifting.shouldUseSifting(lp, params.copy().setObjectiveUpperLimit(10.0)));
    params.mergeFromString("use_sifting: NEVER_DO");
    assertFalse(Sifting.shouldUseSifting(lp, params));
    assertTrue(Sifting.shouldUseSifting(lp,
        parameters(GlopParameters.SolverBehavior.ALWAYS_DO)));
    assertTrue(params.toString().contains("sifting_min_rows: 10"));
  }

  /** A free variable always stays in the working set, too many of them make sifting useless. */
  @Test
  public void testTooManyFreeVariables() {
    final LinearProgram lp = randomWideLp(new Random(2), 5, 100, true);
    for (int col = 0; col < 50; ++col) {
      lp.setVariableBounds(col, -INF, INF);
    }
    assertNull(sift(lp).solution);
  }

  @Test
  public void testIterationLimit() {
    final LinearProgram lp = randomWideLp(new Random(3), 20, 800, true);
    final Sifting.Result result = sift(lp,
        parameters(GlopParameters.SolverBehavior.ALWAYS_DO).setMaxNumberOfIterations(3));
    assertNotNull(result.solution);
    assertEquals(ProblemStatus.INIT, result.solution.status);
    assertTrue(result.numIterations <= 3);
  }

  private static void checkFeasible(String message, LinearProgram lp, double[] x) {
    final double[] activity = new double[lp.numConstraints()];
    for (int col = 0; col < x.length; ++col) {
      assertTrue(x[col] >= lp.variableLowerBounds()[col] - 1e-6
          && x[col] <= lp.variableUpperBounds()[col] + 1e-6, message + " bounds of " + col);
      lp.getSparseColumn(col).addMultipleToDenseVector(x[col], activity);
    }
    for (int row = 0; row < activity.length; ++row) {
      assertTrue(
          activity[row] >= lp.constraintLowerBounds()[row] - 1e-5
              && activity[row] <= lp.constraintUpperBounds()[row] + 1e-5,
          message + " row " + row + ": " + activity[row]);
    }
  }

  /**
   * After the first optimal sub-problem a solve stopped by a limit has a feasible solution, wherever
   * the limit stops it.
   */
  @Test
  public void testLimitKeepsFeasibleSolution() {
    final LinearProgram lp = coveringLp(new Random(11), 24, 1500);
    final Sifting.Result complete = sift(lp);
    assertEquals(ProblemStatus.OPTIMAL, complete.solution.status);
    final double optimum = objective(lp, complete.solution.primalValues);
    boolean feasible = false;
    int numFeasible = 0;
    for (long limit = 1; limit < complete.numIterations; ++limit) {
      final Sifting.Result result = sift(lp,
          parameters(GlopParameters.SolverBehavior.ALWAYS_DO).setMaxNumberOfIterations(limit));
      final String message = "limit " + limit;
      assertNotNull(result.solution, message);
      assertTrue(result.numIterations <= limit, message);
      if (result.solution.status == ProblemStatus.PRIMAL_FEASIBLE) {
        feasible = true;
        ++numFeasible;
        checkFeasible(message, lp, result.solution.primalValues);
        assertTrue(objective(lp, result.solution.primalValues) >= optimum - 1e-6, message);
      } else {
        assertFalse(feasible, message + ": " + result.solution.status);
      }
    }
    assertTrue(numFeasible > 0);
  }

  /** The iterations of sifting count if the full simplex has to solve the problem after it. */
  @Test
  public void testIterationsAfterGivingUp() {
    final LinearProgram lp = coveringLp(new Random(12), 24, 1500);
    final GlopParameters params = parameters(GlopParameters.SolverBehavior.ALWAYS_DO)
        .setSiftingMaxRounds(1).setUsePreprocessing(false).setUseScaling(false);
    final Sifting.Result sifted = sift(lp, params);
    assertNull(sifted.solution);
    assertTrue(sifted.numIterations > 0);
    assertTrue(sifted.deterministicTime > 0.0);

    final LPSolver full = new LPSolver();
    full.setParameters(params.copy().setUseSifting(GlopParameters.SolverBehavior.NEVER_DO));
    assertEquals(ProblemStatus.OPTIMAL, full.solve(lp));
    final long needed = full.getNumberOfSimplexIterations();

    final LPSolver solver = new LPSolver();
    solver.setParameters(params);
    assertEquals(ProblemStatus.OPTIMAL, solver.solve(lp));
    assertFalse(solver.lastSolveUsedSifting());
    assertEquals(sifted.numIterations + needed, solver.getNumberOfSimplexIterations());

    // enough for the full simplex, but not together with sifting
    final LPSolver limited = new LPSolver();
    limited.setParameters(params.copy().setMaxNumberOfIterations(needed + 1));
    assertTrue(limited.solve(lp) != ProblemStatus.OPTIMAL);
    assertTrue(limited.getNumberOfSimplexIterations() <= needed + 1);
    assertEquals(needed + 1, limited.getParameters().getMaxNumberOfIterations());

    // sifting uses all iterations: its feasible solution is the result
    limited.setParameters(params.copy().setMaxNumberOfIterations(sifted.numIterations));
    limited.clear();
    assertEquals(ProblemStatus.PRIMAL_FEASIBLE, limited.solve(lp));
    checkFeasible("sifting only", lp, limited.variableValues());
    assertEquals(sifted.numIterations, limited.getNumberOfSimplexIterations());
  }

  /** The solver with all its preprocessors gives the same answers with and without sifting. */
  @Test
  public void testLPSolver() {
    for (int seed = 0; seed < 40; ++seed) {
      final Random r = new Random(500 + seed);
      final int rows = 5 + r.nextInt(20);
      final LinearProgram lp = randomWideLp(r, rows, rows * 30, seed % 2 == 0);
      final LPSolver full = new LPSolver();
      full.setParameters(parameters(GlopParameters.SolverBehavior.NEVER_DO));
      final LPSolver sifting = new LPSolver();
      sifting.setParameters(parameters(GlopParameters.SolverBehavior.ALWAYS_DO));
      final String message = "seed " + seed;
      assertEquals(full.solve(lp), sifting.solve(lp), message);
      assertEquals(full.getObjectiveValue(), sifting.getObjectiveValue(),
          1e-6 * Math.max(1.0, Math.abs(full.getObjectiveValue())), message);
      assertEquals(GlopParameters.SolverBehavior.ALWAYS_DO,
          sifting.getParameters().getUseSifting());
      assertTrue(sifting.deterministicTime() > 0.0);
      sifting.clear();
      assertEquals(0.0, sifting.deterministicTime());
    }
  }

  /** Without presolve and scaling the solver gives the proof of an infeasible program. */
  @Test
  public void testDualRayOfInfeasibleProgram() {
    for (GlopParameters.SolverBehavior behavior : GlopParameters.SolverBehavior.values()) {
      for (boolean dualSimplex : new boolean[] {false, true}) {
        final LinearProgram lp = new LinearProgram();
        final int first = lp.createNewConstraint();
        final int second = lp.createNewConstraint();
        for (int j = 0; j < 60; ++j) {
          final int col = lp.createNewVariable();
          lp.setVariableBounds(col, 0.0, INF);
          lp.setObjectiveCoefficient(col, 1 + j % 5);
          lp.setCoefficient(first, col, 1.0);
          lp.setCoefficient(second, col, 1.0 + j % 3);
        }
        // x1 + x2 + ... >= 8 contradicts x1 + 2*x2 + ... <= 5
        lp.setConstraintBounds(first, 8.0, INF);
        lp.setConstraintBounds(second, -INF, 5.0);
        lp.cleanUp();
        final LPSolver solver = new LPSolver();
        solver.setParameters(parameters(behavior).setUsePreprocessing(false).setUseScaling(false)
            .setUseDualSimplex(dualSimplex));
        final ProblemStatus status = solver.solve(lp);
        final String message = behavior + " " + dualSimplex + " " + status;
        assertTrue(status == ProblemStatus.PRIMAL_INFEASIBLE
            || status == ProblemStatus.DUAL_UNBOUNDED, message);
        checkInfeasibilityProof(message, lp, solver.getConstraintsDualRay());
      }
    }
  }

  /**
   * The default parameters use sifting from 50 rows, 5000 columns and 18 columns per row on, counted
   * after the presolve.
   */
  @Test
  public void testDefaultThresholds() {
    final LinearProgram lp = coveringLp(new Random(77), 60, 6000);
    final LPSolver solver = new LPSolver();
    assertEquals(ProblemStatus.OPTIMAL, solver.solve(lp));
    assertTrue(solver.lastSolveUsedSifting());
    final LPSolver full = new LPSolver();
    full.setParameters(parameters(GlopParameters.SolverBehavior.NEVER_DO));
    assertEquals(ProblemStatus.OPTIMAL, full.solve(lp));
    assertFalse(full.lastSolveUsedSifting());
    assertEquals(full.getObjectiveValue(), solver.getObjectiveValue(),
        1e-6 * Math.abs(full.getObjectiveValue()));
  }
}
