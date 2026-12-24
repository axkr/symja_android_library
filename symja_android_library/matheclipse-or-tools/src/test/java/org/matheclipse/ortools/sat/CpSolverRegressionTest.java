package org.matheclipse.ortools.sat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.matheclipse.ortools.util.Domain;

/**
 * Small models on the edge cases of CP-SAT bug reports (enforced intervals of negative size,
 * int_mod with target equal to the modulo, enforced no_overlap under fixed search, cumulative with
 * a variable capacity, table values beyond 32 bits, reservoir events with negated or no active
 * literals, large-horizon cumulative) and the solver response fields.
 */
public class CpSolverRegressionTest {

  private static CpSolver solver() {
    CpSolver solver = new CpSolver();
    solver.getParameters().setNumWorkers(1).setMaxTimeInSeconds(20.0);
    return solver;
  }

  @Test
  public void testEnforcedIntervalWithNegativeSizeWhenAbsent() {
    // b => interval [y, 2y) with size y in [-3, 0]; a zero-size interval at y; no_overlap.
    CpModel model = new CpModel();
    BoolVar b = model.newBoolVar("b");
    IntVar y = model.newIntVar(-3, 0, "y");
    IntervalVar i0 =
        model.newOptionalIntervalVar(y, y, LinearExpr.term(y, 2), b, "i0");
    IntervalVar i1 = model.newIntervalVar(y, LinearExpr.constant(0), y, "i1");
    model.addNoOverlap(new IntervalVar[] {i0, i1});
    model.addLinearConstraint(y, 0, Long.MAX_VALUE).onlyEnforceIf(b);
    model.minimize(LinearExpr.weightedSum(new LinearArgument[] {b, y}, new long[] {1, 1}));
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(0, solver.value(b));
    assertEquals(-3, solver.value(y));
    assertEquals(-3.0, solver.objectiveValue(), 0.0);
  }

  @Test
  public void testModuloTargetEqualToModulus() {
    // x in [2, 4] and x == 4 mod 4 == 0: infeasible
    CpModel model = new CpModel();
    IntVar x = model.newIntVar(2, 4, "x");
    model.addModuloEquality(x, LinearExpr.constant(4), 4);
    assertEquals(CpSolverStatus.INFEASIBLE, solver().solve(model));
    // with x in [0, 4] the only solution is 0
    CpModel model2 = new CpModel();
    IntVar z = model2.newIntVar(0, 4, "z");
    model2.addModuloEquality(z, LinearExpr.constant(4), 4);
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model2));
    assertEquals(0, solver.value(z));
  }

  @Test
  public void testEnforcedNoOverlapWithFixedSearch() {
    // b => no_overlap([0,3), [3,5), [2,4)); the last interval overlaps both others
    CpModel model = new CpModel();
    BoolVar b = model.newBoolVar("b");
    IntervalVar a0 = model.newFixedSizeIntervalVar(LinearExpr.constant(0), 3, "a0");
    IntervalVar a1 = model.newFixedSizeIntervalVar(LinearExpr.constant(3), 2, "a1");
    IntervalVar a2 = model.newFixedSizeIntervalVar(LinearExpr.constant(2), 2, "a2");
    model.addNoOverlap(new IntervalVar[] {a0, a1, a2}).onlyEnforceIf(b);
    model.maximize(b);
    CpSolver solver = solver();
    solver.getParameters().setSearchBranching(SatParameters.SearchBranching.FIXED_SEARCH)
        .setUseStrongPropagationInDisjunctive(true);
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(0, solver.value(b));

    // [x+2, x+4) overlaps [0,3) for x = 0 and [4,6) for x = 1
    CpModel model2 = new CpModel();
    IntVar x = model2.newIntVar(0, 1, "x");
    IntervalVar c0 = model2.newFixedSizeIntervalVar(LinearExpr.constant(0), 3, "c0");
    IntervalVar c1 = model2.newFixedSizeIntervalVar(LinearExpr.constant(4), 2, "c1");
    IntervalVar c2 = model2.newFixedSizeIntervalVar(LinearExpr.affine(x, 1, 2), 2, "c2");
    model2.addNoOverlap(new IntervalVar[] {c0, c1, c2});
    model2.maximize(x);
    CpSolver solver2 = solver();
    solver2.getParameters().setSearchBranching(SatParameters.SearchBranching.FIXED_SEARCH)
        .setUseStrongPropagationInDisjunctive(true);
    assertEquals(CpSolverStatus.INFEASIBLE, solver2.solve(model2));
  }

  @Test
  public void testCumulativeWithVariableCapacityInfeasible() {
    // two unit tasks at the same start x in {0, 5}; demands 2 and c, capacity c in [1, 3]
    CpModel model = new CpModel();
    IntVar x = model.newIntVarFromDomain(Domain.fromValues(new long[] {0, 5}), "x");
    IntVar c = model.newIntVar(1, 3, "c");
    IntervalVar t0 = model.newFixedSizeIntervalVar(x, 1, "t0");
    IntervalVar t1 = model.newFixedSizeIntervalVar(x, 1, "t1");
    model.addCumulative(c).addDemand(t0, 2).addDemand(t1, c);
    model.minimize(c);
    CpSolver solver = solver();
    solver.getParameters().setUseDynamicPrecedenceInCumulative(true).setOptimizeWithCore(true);
    assertEquals(CpSolverStatus.INFEASIBLE, solver.solve(model));
  }

  @Test
  public void testTableValuesBeyond32Bits() {
    // 4294967303 = 2^32 + 7 must not be read as 7
    CpModel model = new CpModel();
    IntVar x = model.newIntVar(0, 6_000_000_000L, "x");
    IntVar y = model.newIntVar(0, 10, "y");
    model.addAllowedAssignments(new LinearArgument[] {x, y})
        .addTuple(new long[] {7, 1})
        .addTuple(new long[] {4_294_967_303L, 2})
        .addTuple(new long[] {5_000_000_011L, 3});
    model.addEquality(y, 2);
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(4_294_967_303L, solver.value(x));
    CpModel model2 = new CpModel();
    IntVar u = model2.newIntVar(0, 6_000_000_000L, "u");
    IntVar v = model2.newIntVar(0, 10, "v");
    model2.addAllowedAssignments(new LinearArgument[] {u, v})
        .addTuple(new long[] {7, 1})
        .addTuple(new long[] {4_294_967_303L, 2})
        .addTuple(new long[] {5_000_000_011L, 3});
    model2.minimize(LinearExpr.term(u, -1));
    CpSolver solver2 = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver2.solve(model2));
    assertEquals(5_000_000_011L, solver2.value(u));
    assertEquals(3, solver2.value(v));
  }

  @Test
  public void testReservoirWithNegatedActiveLiteral() {
    // level in [0, 3]: +3 at t=1 when !b, -2 at time s, +1 at t=0 always
    CpModel model = new CpModel();
    BoolVar b = model.newBoolVar("b");
    IntVar s = model.newIntVar(0, 4, "s");
    model.addReservoirConstraint(0, 3)
        .addOptionalEvent(LinearExpr.constant(1), 3, b.not())
        .addOptionalEvent(LinearExpr.affine(s, 1, 0), -2, b.not())
        .addEvent(0, 1);
    // b = 1 leaves only the +1 event (cost 10)
    model.minimize(LinearExpr.weightedSum(new LinearArgument[] {b, s}, new long[] {10, 1}));
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(0, solver.value(b));
    // s = 0 gives level 1 - 2 < 0 at t = 0, s > 1 gives 1 + 3 > 3 at t = 1
    assertEquals(1, solver.value(s));
  }

  @Test
  public void testReservoirWithOnlyFixedEvents() {
    CpModel model = new CpModel();
    IntVar t = model.newIntVar(0, 6, "t");
    model.addReservoirConstraint(0, 2).addEvent(2, 2).addEvent(t, -1).addEvent(5, -1);
    model.minimize(t);
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(2, solver.value(t));
  }

  @Test
  public void testCumulativeLargeHorizonAndCapacity() {
    // capacity * horizon exceeds Long.MAX_VALUE
    final long horizon = 7_000_000_000L;
    final long capacity = Integer.MAX_VALUE;
    final long[][] tasks = {{900_001, 1_100_000_000L}, {700_003, 1_200_000_000L},
        {800_005, 950_000_000L}};
    CpModel model = new CpModel();
    IntVar makespan = model.newIntVar(0, horizon, "makespan");
    IntVar[] starts = new IntVar[tasks.length];
    CumulativeConstraint cumulative = model.addCumulative(capacity);
    for (int i = 0; i < tasks.length; i++) {
      starts[i] = model.newIntVar(0, horizon - tasks[i][0], "s" + i);
      IntervalVar interval = model.newFixedSizeIntervalVar(starts[i], tasks[i][0], "i" + i);
      cumulative.addDemand(interval, tasks[i][1]);
      model.addLinearConstraint(
          LinearExpr.weightedSum(new LinearArgument[] {makespan, starts[i]}, new long[] {1, -1}),
          tasks[i][0], horizon);
    }
    model.minimize(makespan);
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    // task 1 overlaps neither other task; tasks 0 and 2 fit together under the capacity
    assertEquals(900_001 + 700_003, solver.value(makespan));
  }

  @Test
  public void testInnerObjectiveValue() {
    // minimize 3x - 2y + 5 with x + y >= 4, x, y in [0, 3]: optimum x = 1, y = 3
    CpModel model = new CpModel();
    IntVar x = model.newIntVar(0, 3, "x");
    IntVar y = model.newIntVar(0, 3, "y");
    model.addLinearConstraint(
        LinearExpr.weightedSum(new LinearArgument[] {x, y}, new long[] {1, 1}), 4, 6);
    model.minimize(LinearExpr.newBuilder().addTerm(x, 3).addTerm(y, -2).add(5).build());
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    CpSolverResponse response = solver.response();
    assertEquals(2.0, response.getObjectiveValue(), 0.0);
    assertEquals(response.getInnerObjectiveLowerBound(), response.getInnerObjectiveValue());
    // the inner value is the objective without offset and scaling
    assertEquals(-3L, response.getInnerObjectiveValue());
    // proto round trips
    CpSolverResponse copy = CpSolverResponse.parseFrom(response.toByteArray());
    assertEquals(-3L, copy.getInnerObjectiveValue());
    assertEquals(response, copy);
    assertTrue(response.toString().contains("inner_objective_value: -3"), response.toString());
  }

  /**
   * The objective is a function of the target of a maximum: the solutions given to the callback
   * improve strictly, and the last one is the solution of the solver.
   */
  @Test
  public void testObjectiveOnMaximum() {
    java.util.Random r = new java.util.Random(5);
    for (int run = 0; run < 60; run++) {
      CpModel model = new CpModel();
      int n = 3;
      IntVar[] x = new IntVar[n];
      LinearExpr[] terms = new LinearExpr[n];
      long[] offsets = new long[n];
      for (int i = 0; i < n; i++) {
        x[i] = model.newIntVar(0, 5, "x" + i);
        offsets[i] = r.nextInt(7) - 3;
        terms[i] = LinearExpr.affine(x[i], 1, offsets[i]);
      }
      long demand = 3 + r.nextInt(9);
      model.addGreaterOrEqual(LinearExpr.sum(x), demand);
      IntVar target = model.newIntVar(-20, 20, "target");
      // sign * target + shift = max(terms)
      long sign = r.nextBoolean() ? 1 : -1;
      long shift = r.nextInt(5) - 2;
      model.addMaxEquality(LinearExpr.affine(target, sign, shift), terms);
      long coeff = 1 + r.nextInt(3);
      model.minimize(LinearExpr.affine(target, sign * coeff, 4));

      long best = Long.MAX_VALUE;
      for (int a = 0; a <= 5; a++) {
        for (int b = 0; b <= 5; b++) {
          for (int c = 0; c <= 5; c++) {
            if (a + b + c >= demand) {
              long max = Math.max(a + offsets[0], Math.max(b + offsets[1], c + offsets[2]));
              best = Math.min(best, coeff * (max - shift) + 4);
            }
          }
        }
      }
      CpSolver solver = solver();
      java.util.List<Double> values = new java.util.ArrayList<>();
      CpSolverStatus status = solver.solve(model, new CpSolverSolutionCallback() {
        @Override
        public void onSolutionCallback() {
          values.add(objectiveValue());
        }
      });
      assertEquals(CpSolverStatus.OPTIMAL, status, "run " + run);
      assertEquals(best, solver.objectiveValue(), 0.0, "run " + run);
      for (int k = 1; k < values.size(); k++) {
        assertTrue(values.get(k) < values.get(k - 1), "run " + run + ": " + values);
      }
      assertEquals(best, values.get(values.size() - 1), 0.0, "run " + run);
      long max = Long.MIN_VALUE;
      for (int i = 0; i < n; i++) {
        max = Math.max(max, solver.value(x[i]) + offsets[i]);
      }
      assertEquals(max, sign * solver.value(target) + shift, "run " + run);
    }
  }

  /** The target of the maximum is one of its own terms. */
  @Test
  public void testObjectiveOnMaximumWithOwnTarget() {
    CpModel model = new CpModel();
    IntVar x = model.newIntVar(2, 9, "x");
    IntVar y = model.newIntVar(4, 9, "y");
    IntVar target = model.newIntVar(0, 9, "target");
    model.addMaxEquality(target, new LinearArgument[] {x, y, target});
    model.addGreaterOrEqual(LinearExpr.sum(new LinearArgument[] {x, y}), 11);
    model.minimize(target);
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    assertEquals(6.0, solver.objectiveValue(), 0.0);
  }
}
