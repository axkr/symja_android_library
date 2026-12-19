package org.matheclipse.ortools.sat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Circuit and routes constraints on degenerate graphs: fixed sub-cycles that leave a node without
 * a self-loop, or that need two self-loops which exclude each other, a literal shared by two arcs
 * of one node, cycles that miss the depot, nodes without incoming or outgoing arcs, and enforced
 * routes constraints. The fixed sub-cycle models are feasible without the fixation.
 */
public class CircuitRoutesEdgeCaseTest {

  private static CpSolver solver() {
    CpSolver solver = new CpSolver();
    solver.getParameters().setNumWorkers(1).setMaxTimeInSeconds(20.0);
    return solver;
  }

  /** All solutions as strings of 0/1 values of <code>vars</code>. */
  private static Set<String> allSolutions(CpModel model, BoolVar... vars) {
    CpSolver solver = solver();
    solver.getParameters().setEnumerateAllSolutions(true);
    Set<String> result = new HashSet<>();
    CpSolverStatus status = solver.solve(model, new CpSolverSolutionCallback() {
      @Override
      public void onSolutionCallback() {
        StringBuilder buf = new StringBuilder();
        for (BoolVar v : vars) {
          buf.append(booleanValue(v) ? '1' : '0');
        }
        result.add(buf.toString());
      }
    });
    if (result.isEmpty()) {
      assertEquals(CpSolverStatus.INFEASIBLE, status);
    } else {
      assertEquals(CpSolverStatus.OPTIMAL, status);
    }
    return result;
  }

  /**
   * Tour 0 -> 1 -> 2 -> 3 -> 0 with the chords 1 -> 3 and 3 -> 1; only node 2 may be skipped.
   * Fixing both chords closes 1 -> 3 -> 1 and leaves node 0 outside.
   */
  private static CpSolverStatus chordCircuit(boolean fixChords) {
    CpModel model = new CpModel();
    BoolVar[] tour = new BoolVar[4];
    for (int i = 0; i < 4; i++) {
      tour[i] = model.newBoolVar("t" + i);
    }
    BoolVar u = model.newBoolVar("u");
    BoolVar v = model.newBoolVar("v");
    BoolVar skip2 = model.newBoolVar("skip2");
    model.addCircuit().addArc(0, 1, tour[0]).addArc(1, 2, tour[1]).addArc(2, 3, tour[2])
        .addArc(3, 0, tour[3]).addArc(1, 3, u).addArc(3, 1, v).addArc(2, 2, skip2);
    if (fixChords) {
      model.addEquality(u, 1);
      model.addEquality(v, 1);
    }
    return solver().solve(model);
  }

  @Test
  public void testCircuitFixedSubcycleLeavesNodeWithoutSelfLoop() {
    assertEquals(CpSolverStatus.OPTIMAL, chordCircuit(false));
    assertEquals(CpSolverStatus.INFEASIBLE, chordCircuit(true));
  }

  /**
   * Nodes 0 and 1 connect to each other and to nodes 2 and 3, which have the self-loops x and
   * not(x). Fixing 0 -> 1 -> 0 requires both nodes 2 and 3 to be skipped.
   */
  private static CpSolverStatus exclusiveSelfLoops(boolean fixPair) {
    CpModel model = new CpModel();
    BoolVar c = model.newBoolVar("c");
    BoolVar d = model.newBoolVar("d");
    BoolVar x = model.newBoolVar("x");
    CircuitConstraint circuit = model.addCircuit().addArc(0, 1, c).addArc(1, 0, d)
        .addArc(2, 2, x).addArc(3, 3, x.not());
    int k = 0;
    for (int i = 0; i < 2; i++) {
      for (int j = 2; j < 4; j++) {
        circuit.addArc(i, j, model.newBoolVar("in" + k)).addArc(j, i, model.newBoolVar("out" + k));
        k++;
      }
    }
    if (fixPair) {
      model.addEquality(c, 1);
      model.addEquality(d, 1);
    }
    return solver().solve(model);
  }

  @Test
  public void testCircuitFixedSubcycleNeedsExclusiveSelfLoops() {
    assertEquals(CpSolverStatus.OPTIMAL, exclusiveSelfLoops(false));
    assertEquals(CpSolverStatus.INFEASIBLE, exclusiveSelfLoops(true));
  }

  @Test
  public void testCircuitAllSkippedOrBothVisited() {
    // two nodes with self-loops and arcs both ways: a node can't form a circuit on its own
    CpModel model = new CpModel();
    BoolVar s0 = model.newBoolVar("s0");
    BoolVar s1 = model.newBoolVar("s1");
    BoolVar a = model.newBoolVar("a");
    BoolVar b = model.newBoolVar("b");
    model.addCircuit().addArc(0, 0, s0).addArc(1, 1, s1).addArc(0, 1, a).addArc(1, 0, b);
    assertEquals(Set.of("1100", "0011"), allSolutions(model, s0, s1, a, b));
  }

  @Test
  public void testCircuitSameLiteralOnBothArcsLeavingANode() {
    // node 0 leaves by 0 -> 1 or 0 -> 2, both labelled m: never exactly one of them is true
    CpModel model = new CpModel();
    BoolVar m = model.newBoolVar("m");
    model.addCircuit().addArc(0, 1, m).addArc(0, 2, m).addArc(1, 2, model.newBoolVar("n"))
        .addArc(2, 0, model.newBoolVar("o")).addArc(1, 0, model.newBoolVar("p"))
        .addArc(2, 1, model.newBoolVar("q"));
    assertEquals(CpSolverStatus.INFEASIBLE, solver().solve(model));

    // with a literal of its own for 0 -> 2 the tour 0 -> 1 -> 2 -> 0 exists
    CpModel model2 = new CpModel();
    model2.addCircuit().addArc(0, 1, model2.newBoolVar("m1")).addArc(0, 2, model2.newBoolVar("m2"))
        .addArc(1, 2, model2.newBoolVar("n")).addArc(2, 0, model2.newBoolVar("o"))
        .addArc(1, 0, model2.newBoolVar("p")).addArc(2, 1, model2.newBoolVar("q"));
    assertEquals(CpSolverStatus.OPTIMAL, solver().solve(model2));
  }

  @Test
  public void testRoutesStarThroughDepotFixesAllArcs() {
    // every customer i in {1, 2, 3} has only 0 -> i and i -> 0
    CpModel model = new CpModel();
    BoolVar[] arcs = new BoolVar[6];
    MultipleCircuitConstraint routes = model.addMultipleCircuit();
    for (int i = 1; i <= 3; i++) {
      arcs[2 * i - 2] = model.newBoolVar("out" + i);
      arcs[2 * i - 1] = model.newBoolVar("in" + i);
      routes.addArc(0, i, arcs[2 * i - 2]).addArc(i, 0, arcs[2 * i - 1]);
    }
    assertEquals(Set.of("111111"), allSolutions(model, arcs));
  }

  /** Route 0 -> 1 -> 2 -> 3 -> 0 with the back arc 3 -> 2; fixing 2 -> 3 and 3 -> 2 cuts 2, 3 off. */
  private static CpSolverStatus routeWithBackArc(boolean fixCycle) {
    CpModel model = new CpModel();
    BoolVar f = model.newBoolVar("f");
    BoolVar g = model.newBoolVar("g");
    model.addMultipleCircuit().addArc(0, 1, model.newBoolVar("a")).addArc(1, 0, model.newBoolVar("b"))
        .addArc(1, 2, model.newBoolVar("e")).addArc(2, 3, f).addArc(3, 2, g)
        .addArc(3, 0, model.newBoolVar("h"));
    if (fixCycle) {
      model.addEquality(f, 1);
      model.addEquality(g, 1);
    }
    return solver().solve(model);
  }

  @Test
  public void testRoutesFixedCycleAwayFromDepot() {
    assertEquals(CpSolverStatus.OPTIMAL, routeWithBackArc(false));
    assertEquals(CpSolverStatus.INFEASIBLE, routeWithBackArc(true));
  }

  @Test
  public void testRoutesNodeWithoutOutgoingOrIncomingArc() {
    // node 2 can be entered but not left
    CpModel model = new CpModel();
    BoolVar a = model.newBoolVar("a");
    BoolVar b = model.newBoolVar("b");
    BoolVar c = model.newBoolVar("c");
    model.addMultipleCircuit().addArc(0, 1, a).addArc(1, 0, b).addArc(0, 2, c);
    assertEquals(CpSolverStatus.INFEASIBLE, solver().solve(model));

    // node 2 can be left but not entered
    CpModel model2 = new CpModel();
    BoolVar d = model2.newBoolVar("d");
    BoolVar e = model2.newBoolVar("e");
    BoolVar f = model2.newBoolVar("f");
    model2.addMultipleCircuit().addArc(0, 1, d).addArc(1, 0, e).addArc(2, 0, f);
    assertEquals(CpSolverStatus.INFEASIBLE, solver().solve(model2));
  }

  @Test
  public void testRoutesSameLiteralOnTwoArcsLeavingACustomer() {
    // customer 3 is entered only by 2 -> 3, and its literal k also labels 3 -> 1 and 3 -> 0
    CpModel model = new CpModel();
    BoolVar k = model.newBoolVar("k");
    model.addMultipleCircuit().addArc(0, 1, model.newBoolVar("a"))
        .addArc(1, 0, model.newBoolVar("b")).addArc(0, 2, model.newBoolVar("c"))
        .addArc(2, 0, model.newBoolVar("d")).addArc(1, 2, model.newBoolVar("e")).addArc(2, 3, k)
        .addArc(3, 1, k).addArc(3, 0, k);
    assertEquals(CpSolverStatus.INFEASIBLE, solver().solve(model));
  }

  @Test
  public void testRoutesCustomerVisitedOrSkipped() {
    // customer 1 is visited (0 -> 1 -> 0) or skipped (1 -> 1); customer 2 is always skipped
    CpModel model = new CpModel();
    BoolVar go = model.newBoolVar("go");
    BoolVar back = model.newBoolVar("back");
    BoolVar skip = model.newBoolVar("skip");
    BoolVar skip2 = model.newBoolVar("skip2");
    model.addEquality(skip2, 1);
    model.addMultipleCircuit().addArc(0, 1, go).addArc(1, 0, back).addArc(1, 1, skip)
        .addArc(2, 2, skip2);
    assertEquals(Set.of("1101", "0011"), allSolutions(model, go, back, skip, skip2));
  }

  @Test
  public void testEnforcedRoutesWithOptionalCustomer() {
    // e => routes: customer 1 by 0 -> 1 -> 0; customer 2 by 0 -> 2 -> 0 or skipped by 2 -> 2
    CpModel model = new CpModel();
    BoolVar a = model.newBoolVar("a");
    BoolVar b = model.newBoolVar("b");
    BoolVar c = model.newBoolVar("c");
    BoolVar d = model.newBoolVar("d");
    BoolVar s = model.newBoolVar("s");
    BoolVar e = model.newBoolVar("e");
    model.addMultipleCircuit().addArc(0, 1, a).addArc(1, 0, b).addArc(0, 2, c).addArc(2, 0, d)
        .addArc(2, 2, s).onlyEnforceIf(e);
    Set<String> solutions = allSolutions(model, a, b, c, d, s, e);
    // e false: all 32 assignments of the arcs; e true: the two routings
    assertEquals(34, solutions.size());
    Set<String> enforced = new HashSet<>();
    for (String sol : solutions) {
      if (sol.endsWith("1")) {
        enforced.add(sol);
      }
    }
    assertEquals(Set.of("110011", "111101"), enforced);
  }

  @Test
  public void testRoutesEnforcedByALiteralAndItsNegation() {
    // the same routes constraint under f and under not(f), with arrival times along the arcs
    CpModel model = new CpModel();
    BoolVar f = model.newBoolVar("f");
    BoolVar[] arc = new BoolVar[4];
    for (int i = 0; i < 4; i++) {
      arc[i] = model.newBoolVar("arc" + i);
    }
    IntVar[] time = new IntVar[4];
    for (int i = 0; i < 4; i++) {
      time[i] = model.newIntVar(0, 6, "t" + i);
    }
    for (Literal enf : new Literal[] {f, f.not()}) {
      model.addMultipleCircuit().addArc(0, 1, arc[0]).addArc(1, 2, arc[1]).addArc(2, 3, arc[2])
          .addArc(3, 0, arc[3]).onlyEnforceIf(enf);
    }
    for (int i = 0; i < 3; i++) {
      model.addLinearConstraint(LinearExpr.weightedSum(new LinearArgument[] {time[i + 1], time[i]},
          new long[] {1, -1}), 2, 6).onlyEnforceIf(arc[i]);
    }
    CpSolver solver = solver();
    assertEquals(CpSolverStatus.OPTIMAL, solver.solve(model));
    for (int i = 0; i < 4; i++) {
      assertTrue(solver.booleanValue(arc[i]));
    }
    for (int i = 0; i < 3; i++) {
      assertTrue(solver.value(time[i + 1]) - solver.value(time[i]) >= 2);
    }
  }
}
