// Copyright 2010-2025 Google LLC
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//     http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modified for the Symja matheclipse-or-tools module: ported from ortools/glop/sifting.h/.cc
// C++ to Java, see NOTICE in the module root.

package org.matheclipse.ortools.glop;

import java.util.Arrays;
import org.matheclipse.ortools.lpdata.ConstraintStatus;
import org.matheclipse.ortools.lpdata.LinearProgram;
import org.matheclipse.ortools.lpdata.LpTypes;
import org.matheclipse.ortools.lpdata.LpUtils;
import org.matheclipse.ortools.lpdata.ProblemSolution;
import org.matheclipse.ortools.lpdata.SparseColumn;
import org.matheclipse.ortools.lpdata.VariableStatus;
import org.matheclipse.ortools.util.TimeLimit;

/**
 * Sifting for linear programs with many more columns than rows: column generation on the explicit
 * columns of the matrix.
 *
 * <p>
 * A small working set of columns is solved with the {@link RevisedSimplex} while all the other
 * columns are fixed at a finite bound. The excluded columns are then priced against the dual values
 * (if the sub-problem is optimal) or against its dual ray (if it is infeasible), and the most
 * violating ones enter the working set. When no excluded column violates, the answer of the
 * sub-problem holds for the full problem.
 *
 * <ul>
 * <li>Every variable is shifted once so that its finite bound of smallest magnitude is zero. The
 * excluded columns are then all at zero, and adding columns never changes the constraint bounds, so
 * the simplex can continue from its last factorization.
 * <li>The working set starts with the free variables, the cheapest singleton column of each row and
 * the cheapest normalized columns, up to twice the number of rows.
 * <li>The first round uses the dual simplex, the next ones the primal simplex with DEVEX pricing.
 * <li>When the working set exceeds six times the number of rows, columns at their inactive bound
 * with a clearly positive reduced cost are evicted.
 * </ul>
 */
final class Sifting {

  /** Maximum number of evictions of a solve, against cycling. */
  private static final int MAX_COMPACTIONS = 10;

  /** Deterministic time of one matrix entry read by the pricing. */
  private static final double PRICING_DETERMINISTIC_TIME_SCALE = 1e-8;

  private static final double EPSILON = Math.ulp(1.0);

  /** Relative noise of the entries of a dual ray. */
  private static final double RAY_NOISE_FACTOR = (1 << 6) * EPSILON;

  /** Lower limit of the pricing tolerance. */
  private static final double MIN_PRICING_TOLERANCE = (1 << 16) * EPSILON;

  /** The result of a sifting solve. */
  static final class Result {
    /**
     * The solution, including the problem status; <code>null</code> if sifting gave up and the full
     * problem has to be solved.
     */
    final ProblemSolution solution;

    /** The number of simplex iterations of all rounds. */
    final long numIterations;

    /** The deterministic time of the simplex and of the pricing. */
    final double deterministicTime;

    /** The primal ray of an unbounded problem, otherwise empty. */
    double[] primalRay = new double[0];

    /** The dual ray of an infeasible problem in minimization orientation, otherwise empty. */
    double[] dualRay = new double[0];

    /** The combination of the matrix rows given by the dual ray, for all columns. */
    double[] dualRayRowCombination = new double[0];

    Result(ProblemSolution solution, long numIterations, double deterministicTime) {
      this.solution = solution;
      this.numIterations = numIterations;
      this.deterministicTime = deterministicTime;
    }
  }

  /** Columns with a score, in parallel arrays. */
  static final class ScoredColumns {
    int[] cols = new int[16];
    double[] scores = new double[16];
    int size;

    void clear() {
      size = 0;
    }

    void add(int col, double score) {
      if (size == cols.length) {
        cols = Arrays.copyOf(cols, 2 * size);
        scores = Arrays.copyOf(scores, 2 * size);
      }
      cols[size] = col;
      scores[size++] = score;
    }

    /** The columns in ascending order. */
    int[] sortedColumns() {
      final int[] result = Arrays.copyOf(cols, size);
      Arrays.sort(result);
      return result;
    }

    /**
     * Keeps the <code>k</code> columns with the largest (or smallest) scores, in any order. Among
     * equal scores the lower column index wins.
     */
    void keepBest(int k, boolean largestFirst) {
      if (k >= size) {
        return;
      }
      int lo = 0;
      int hi = size - 1;
      while (lo < hi) {
        final int mid = (lo + hi) >>> 1;
        final double pivotScore = scores[mid];
        final int pivotCol = cols[mid];
        int i = lo;
        int j = hi;
        while (i <= j) {
          while (isBefore(scores[i], cols[i], pivotScore, pivotCol, largestFirst)) {
            ++i;
          }
          while (isBefore(pivotScore, pivotCol, scores[j], cols[j], largestFirst)) {
            --j;
          }
          if (i <= j) {
            final double score = scores[i];
            scores[i] = scores[j];
            scores[j] = score;
            final int col = cols[i];
            cols[i++] = cols[j];
            cols[j--] = col;
          }
        }
        if (k <= j) {
          hi = j;
        } else if (k >= i) {
          lo = i;
        } else {
          break;
        }
      }
      size = k;
    }

    private static boolean isBefore(double scoreA, int colA, double scoreB, int colB,
        boolean largestFirst) {
      if (scoreA != scoreB) {
        return largestFirst ? scoreA > scoreB : scoreA < scoreB;
      }
      return colA < colB;
    }
  }

  private final LinearProgram lp;
  private final GlopParameters parameters;
  private final TimeLimit timeLimit;
  private final SolverLogger logger;
  private final int numRows;
  private final int numCols;

  /** 1 for a minimization, -1 for a maximization problem. */
  private final double optimizationSign;

  private final double[] shiftedConstraintLb;
  private final double[] shiftedConstraintUb;
  private double shiftedObjectiveOffset;

  /** The bound subtracted from each variable. */
  private final double[] colShift;
  private final double[] shiftedLb;
  private final double[] shiftedUb;

  /** The inverse of the Euclidean norm of each column, at most 1. */
  private final double[] colInverseNorm;

  /** The status of each column while it is outside of the working set. */
  private final VariableStatus[] fixedStatus;
  private final boolean[] inWorkingSet;

  /** The columns of the sub-problem, as column indices of the full problem. */
  private int[] workingCols;
  private int numWorkingCols;

  private final LinearProgram subLp = new LinearProgram();
  private final RevisedSimplex subSimplex = new RevisedSimplex();

  private final double[] dualValues;
  private final ScoredColumns violatingCols = new ScoredColumns();
  private long totalIterations;
  private double pricingDeterministicTime;

  /**
   * The solution of the last optimal sub-problem. It is feasible for the full problem, because the
   * excluded columns are at a bound. <code>null</code> before the first one.
   */
  private ProblemSolution lastFeasibleSolution;

  private Sifting(LinearProgram lp, GlopParameters parameters, TimeLimit timeLimit,
      SolverLogger logger) {
    this.lp = lp;
    this.parameters = parameters;
    this.timeLimit = timeLimit;
    this.logger = logger;
    this.numRows = lp.numConstraints();
    this.numCols = lp.numVariables();
    this.optimizationSign = lp.isMaximizationProblem() ? -1.0 : 1.0;
    this.shiftedConstraintLb = Arrays.copyOf(lp.constraintLowerBounds(), numRows);
    this.shiftedConstraintUb = Arrays.copyOf(lp.constraintUpperBounds(), numRows);
    this.colShift = new double[numCols];
    this.shiftedLb = new double[numCols];
    this.shiftedUb = new double[numCols];
    this.colInverseNorm = new double[numCols];
    this.fixedStatus = new VariableStatus[numCols];
    this.inWorkingSet = new boolean[numCols];
    this.workingCols = new int[Math.max(16, Math.min(numCols, 3 * Math.min(numRows, 1 << 28)))];
    this.dualValues = new double[numRows];
  }

  /**
   * Returns true if sifting should be tried: as given by <code>use_sifting</code> and the size
   * thresholds, and only without objective limits.
   */
  static boolean shouldUseSifting(LinearProgram lp, GlopParameters parameters) {
    if (parameters.getUseSifting() == GlopParameters.SolverBehavior.NEVER_DO) {
      return false;
    }
    if (parameters.getObjectiveLowerLimit() > -LpTypes.INFINITY
        || parameters.getObjectiveUpperLimit() < LpTypes.INFINITY) {
      return false;
    }
    if (parameters.getUseSifting() == GlopParameters.SolverBehavior.ALWAYS_DO) {
      return true;
    }
    final int rows = lp.numConstraints();
    final int cols = lp.numVariables();
    return rows >= parameters.getSiftingMinRows() && cols >= parameters.getSiftingMinColumns()
        && cols >= parameters.getSiftingMinColToRowRatio() * rows;
  }

  /**
   * Solves the linear program with sifting. The solution of the result is <code>null</code> if
   * sifting can't be applied (for example with too many free variables) or gives up (the simplex
   * failed on a sub-problem, or the working set came close to the full matrix); the caller then has
   * to solve the full problem. The iterations and the time used until then are in the result.
   */
  static Result solve(LinearProgram lp, GlopParameters parameters, TimeLimit timeLimit,
      SolverLogger logger) {
    if (lp.numConstraints() <= 0 || lp.numVariables() <= 0) {
      return new Result(null, 0L, 0.0);
    }
    return new Sifting(lp, parameters, timeLimit, logger).solve();
  }

  /** <code>a - b</code> rounded down; an infinite <code>a</code> is returned unchanged. */
  static double subtractRoundDown(double a, double b) {
    final double difference = a - b;
    return subtractionError(a, b, difference) < 0.0 ? Math.nextDown(difference) : difference;
  }

  /** <code>a - b</code> rounded up; an infinite <code>a</code> is returned unchanged. */
  static double subtractRoundUp(double a, double b) {
    final double difference = a - b;
    return subtractionError(a, b, difference) > 0.0 ? Math.nextUp(difference) : difference;
  }

  /** The exact value of <code>(a - b) - difference</code>, 0 if a term isn't finite. */
  private static double subtractionError(double a, double b, double difference) {
    if (!LpTypes.isFinite(difference)) {
      return 0.0;
    }
    final double bVirtual = a - difference;
    final double aVirtual = difference + bVirtual;
    final double error = (a - aVirtual) + (bVirtual - b);
    return Double.isNaN(error) ? 0.0 : error;
  }

  /** Adds <code>value</code> to the compensated sum (Neumaier) in entry <code>i</code>. */
  private static void addCompensated(double[] sums, double[] compensations, int i, double value) {
    final double sum = sums[i];
    final double newSum = sum + value;
    compensations[i] +=
        Math.abs(sum) >= Math.abs(value) ? (sum - newSum) + value : (value - newSum) + sum;
    sums[i] = newSum;
  }

  private void addWorkingCol(int col) {
    if (numWorkingCols == workingCols.length) {
      workingCols = Arrays.copyOf(workingCols, 2 * numWorkingCols);
    }
    workingCols[numWorkingCols++] = col;
    inWorkingSet[col] = true;
  }

  /**
   * Computes the shifts of all variables, the shifted bounds and the objective offset. Returns false
   * on an overflow, or if there are too many free variables: these have no bound to be fixed at and
   * always stay in the working set.
   */
  private boolean initializeColumnShifts() {
    final double[] lbs = lp.variableLowerBounds();
    final double[] ubs = lp.variableUpperBounds();
    final double[] obj = lp.objectiveCoefficients();

    // Compensated sums, so that large cancelling shifts don't lose the small ones. The last entry
    // is the objective offset.
    final double[] sums = new double[numRows + 1];
    final double[] compensations = new double[numRows + 1];
    addCompensated(sums, compensations, numRows, lp.objectiveOffset());

    int numFreeCols = 0;
    for (int col = 0; col < numCols; ++col) {
      final double lb = lbs[col];
      final double ub = ubs[col];
      final SparseColumn column = lp.getSparseColumn(col);
      if (lb == -LpTypes.INFINITY && ub == LpTypes.INFINITY) {
        shiftedLb[col] = lb;
        shiftedUb[col] = ub;
        fixedStatus[col] = VariableStatus.FREE;
        addWorkingCol(col);
        ++numFreeCols;
      } else {
        final double shift;
        if (lb == ub) {
          shift = lb;
          fixedStatus[col] = VariableStatus.FIXED_VALUE;
        } else if (lb > -LpTypes.INFINITY
            && (ub == LpTypes.INFINITY || Math.abs(lb) <= Math.abs(ub))) {
          shift = lb;
          fixedStatus[col] = VariableStatus.AT_LOWER_BOUND;
        } else {
          shift = ub;
          fixedStatus[col] = VariableStatus.AT_UPPER_BOUND;
        }
        colShift[col] = shift;
        // rounded outward: the shift must not cut off feasible points
        shiftedLb[col] = subtractRoundDown(lb, shift);
        shiftedUb[col] = subtractRoundUp(ub, shift);
        if ((LpTypes.isFinite(lb) && !LpTypes.isFinite(shiftedLb[col]))
            || (LpTypes.isFinite(ub) && !LpTypes.isFinite(shiftedUb[col]))) {
          return false;
        }
        if (shift != 0.0) {
          for (int k = 0; k < column.numEntries(); ++k) {
            addCompensated(sums, compensations, column.entryRow(k),
                shift * column.entryCoefficient(k));
          }
          addCompensated(sums, compensations, numRows, shift * obj[col]);
        }
      }
      colInverseNorm[col] = 1.0 / Math.max(1.0, Math.sqrt(column.squaredNorm()));
    }

    shiftedObjectiveOffset = sums[numRows] + compensations[numRows];
    if (!LpTypes.isFinite(shiftedObjectiveOffset)) {
      return false;
    }
    for (int row = 0; row < numRows; ++row) {
      final double rowShift = sums[row] + compensations[row];
      if (!LpTypes.isFinite(rowShift)) {
        return false;
      }
      if (LpTypes.isFinite(shiftedConstraintLb[row])) {
        shiftedConstraintLb[row] = subtractRoundDown(shiftedConstraintLb[row], rowShift);
        if (!LpTypes.isFinite(shiftedConstraintLb[row])) {
          return false;
        }
      }
      if (LpTypes.isFinite(shiftedConstraintUb[row])) {
        shiftedConstraintUb[row] = subtractRoundUp(shiftedConstraintUb[row], rowShift);
        if (!LpTypes.isFinite(shiftedConstraintUb[row])) {
          return false;
        }
      }
    }

    if (numFreeCols >= numCols / 2) {
      return false;
    }
    return parameters.getUseSifting() != GlopParameters.SolverBehavior.LET_SOLVER_DECIDE
        || numFreeCols * 10L <= numRows;
  }

  /** True if the column can enter the working set. */
  private boolean isExcludedAndNotFixed(int col) {
    return !inWorkingSet[col] && fixedStatus[col] != VariableStatus.FIXED_VALUE;
  }

  /** The normalized cost of moving the excluded column away from its bound. */
  private double directedCostScore(int col) {
    final double cost = optimizationSign * lp.objectiveCoefficients()[col];
    return (fixedStatus[col] == VariableStatus.AT_LOWER_BOUND ? cost : -cost) * colInverseNorm[col];
  }

  private void selectInitialWorkingSet() {
    final int targetSize = (int) Math.max(1L, Math.min(numCols / 2, 2L * numRows));

    // the cheapest singleton column of each row makes the row feasible without fill-in
    if (numWorkingCols < targetSize) {
      final int[] rowSingleton = new int[numRows];
      Arrays.fill(rowSingleton, LpTypes.INVALID_COL);
      final double[] rowScore = new double[numRows];
      Arrays.fill(rowScore, LpTypes.INFINITY);
      for (int col = 0; col < numCols; ++col) {
        final SparseColumn column = lp.getSparseColumn(col);
        if (column.numEntries() != 1 || !isExcludedAndNotFixed(col)) {
          continue;
        }
        final int row = column.entryRow(0);
        final double score = directedCostScore(col);
        if (score < rowScore[row]) {
          rowScore[row] = score;
          rowSingleton[row] = col;
        }
      }
      for (int row = 0; row < numRows && numWorkingCols < targetSize; ++row) {
        if (rowSingleton[row] != LpTypes.INVALID_COL) {
          addWorkingCol(rowSingleton[row]);
        }
      }
    }

    if (numWorkingCols < targetSize) {
      final ScoredColumns candidates = new ScoredColumns();
      for (int col = 0; col < numCols; ++col) {
        if (isExcludedAndNotFixed(col)) {
          candidates.add(col, directedCostScore(col));
        }
      }
      candidates.keepBest(targetSize - numWorkingCols, false);
      for (int i = 0; i < candidates.size; ++i) {
        addWorkingCol(candidates.cols[i]);
      }
    }
    Arrays.sort(workingCols, 0, numWorkingCols);
  }

  /** Appends the working columns from index <code>first</code> on to the sub-problem. */
  private void appendColumnsToSubLp(int first) {
    final double[] obj = lp.objectiveCoefficients();
    for (int i = first; i < numWorkingCols; ++i) {
      final int col = workingCols[i];
      final int subCol = subLp.createNewVariable();
      subLp.setObjectiveCoefficient(subCol, obj[col]);
      subLp.setVariableBounds(subCol, shiftedLb[col], shiftedUb[col]);
      subLp.getMutableSparseColumn(subCol).populateFromSparseVector(lp.getSparseColumn(col));
    }
    subLp.cleanUp();
  }

  private void rebuildSubLp() {
    subLp.clear();
    subLp.setMaximizationProblem(lp.isMaximizationProblem());
    subLp.setObjectiveOffset(shiftedObjectiveOffset);
    subLp.setObjectiveScalingFactor(lp.objectiveScalingFactor());
    for (int row = 0; row < numRows; ++row) {
      subLp.createNewConstraint();
      subLp.setConstraintBounds(row, shiftedConstraintLb[row], shiftedConstraintUb[row]);
    }
    appendColumnsToSubLp(0);
  }

  /** The value of a non-basic variable at its original bound. */
  private double nonBasicValue(VariableStatus status, int col) {
    switch (status) {
      case AT_LOWER_BOUND:
      case FIXED_VALUE:
        return lp.variableLowerBounds()[col];
      case AT_UPPER_BOUND:
        return lp.variableUpperBounds()[col];
      default:
        return 0.0;
    }
  }

  private boolean limitReached() {
    return timeLimit.limitReached() || (parameters.getMaxNumberOfIterations() >= 0
        && totalIterations >= parameters.getMaxNumberOfIterations());
  }

  /** The last feasible solution, or an empty one, for a solve stopped by a limit. */
  private Result interrupted() {
    if (lastFeasibleSolution != null) {
      return newResult(lastFeasibleSolution);
    }
    final ProblemSolution solution = new ProblemSolution(numRows, numCols);
    solution.status = ProblemStatus.INIT;
    return newResult(solution);
  }

  /**
   * A result without a solution: the full problem has to be solved. If no iterations or time are
   * left for that, the last feasible solution is returned instead.
   */
  private Result giveUp() {
    return lastFeasibleSolution != null && limitReached() ? interrupted() : newResult(null);
  }

  private Result newResult(ProblemSolution solution) {
    return new Result(solution, totalIterations,
        pricingDeterministicTime + subSimplex.deterministicTime());
  }

  /** The solution of the full problem from the one of the sub-problem. */
  private Result expandSolution(ProblemStatus status) {
    final ProblemSolution solution = new ProblemSolution(numRows, numCols);
    solution.status = status;
    for (int col = 0; col < numCols; ++col) {
      solution.variableStatuses[col] = fixedStatus[col];
      solution.primalValues[col] = nonBasicValue(fixedStatus[col], col);
    }
    for (int subCol = 0; subCol < numWorkingCols; ++subCol) {
      final int col = workingCols[subCol];
      final VariableStatus subStatus = subSimplex.getVariableStatus(subCol);
      solution.variableStatuses[col] = subStatus;
      solution.primalValues[col] = subStatus == VariableStatus.BASIC
          ? subSimplex.getVariableValue(subCol) + colShift[col]
          : nonBasicValue(subStatus, col);
    }

    final double[] lbs = lp.constraintLowerBounds();
    final double[] ubs = lp.constraintUpperBounds();
    for (int row = 0; row < numRows; ++row) {
      final double dualValue = subSimplex.getDualValue(row);
      ConstraintStatus constraintStatus = subSimplex.getConstraintStatus(row);
      if (constraintStatus == ConstraintStatus.FIXED_VALUE && lbs[row] != ubs[row]) {
        // the shift made the bounds of a narrow range equal
        constraintStatus = optimizationSign * dualValue >= 0.0 ? ConstraintStatus.AT_LOWER_BOUND
            : ConstraintStatus.AT_UPPER_BOUND;
      }
      solution.dualValues[row] = dualValue;
      solution.constraintStatuses[row] = constraintStatus;
    }

    final Result result = newResult(solution);
    if (status == ProblemStatus.PRIMAL_UNBOUNDED || status == ProblemStatus.DUAL_INFEASIBLE) {
      final double[] subRay = subSimplex.getPrimalRay();
      result.primalRay = new double[numCols];
      for (int subCol = 0; subCol < numWorkingCols; ++subCol) {
        result.primalRay[workingCols[subCol]] = subRay[subCol];
      }
    } else if (isInfeasible(status)) {
      result.dualRay = subSimplex.getDualRay().clone();
      result.dualRayRowCombination = new double[numCols];
      for (int col = 0; col < numCols; ++col) {
        result.dualRayRowCombination[col] = lp.getSparseColumn(col).scalarProduct(result.dualRay);
      }
    }
    return result;
  }

  private static boolean isInfeasible(ProblemStatus status) {
    return status == ProblemStatus.PRIMAL_INFEASIBLE || status == ProblemStatus.DUAL_UNBOUNDED;
  }

  /**
   * Collects the excluded columns whose reduced cost improves the objective of the optimal
   * sub-problem.
   */
  private void priceForOptimality(double tolerance) {
    for (int row = 0; row < numRows; ++row) {
      dualValues[row] = subSimplex.getDualValue(row);
    }
    final double[] obj = lp.objectiveCoefficients();
    long operations = 0;
    for (int col = 0; col < numCols; ++col) {
      if (!isExcludedAndNotFixed(col)) {
        continue;
      }
      final SparseColumn column = lp.getSparseColumn(col);
      operations += column.numEntries() + 1;
      final double reducedCost =
          optimizationSign * (obj[col] - column.scalarProduct(dualValues));
      final double violation =
          fixedStatus[col] == VariableStatus.AT_LOWER_BOUND ? -reducedCost : reducedCost;
      if (violation > tolerance * Math.max(1.0, Math.abs(obj[col]))) {
        violatingCols.add(col, violation * colInverseNorm[col]);
      }
    }
    advancePricingTime(operations);
  }

  /**
   * Collects the excluded columns which can break the infeasibility proof given by the dual ray of
   * the sub-problem. Returns false if the ray is zero.
   *
   * <p>
   * The tolerance is computed per column: the first term bounds the cancellation error of the scalar
   * product, the second one the noise of the ray entries. A tolerance scaled by the norm of the ray
   * alone would miss columns touching only its small entries, and prove a feasible problem
   * infeasible.
   */
  private boolean priceWithDualRay(double[] dualRay) {
    final double rayNorm = LpUtils.infinityNorm(dualRay);
    if (rayNorm == 0.0) {
      return false;
    }
    final double tolerance = parameters.getDualFeasibilityTolerance();
    long operations = 0;
    for (int col = 0; col < numCols; ++col) {
      if (!isExcludedAndNotFixed(col)) {
        continue;
      }
      final SparseColumn column = lp.getSparseColumn(col);
      final int numEntries = column.numEntries();
      operations += numEntries + 1;
      double dot = 0.0;
      double absDot = 0.0;
      double l1Norm = 0.0;
      for (int k = 0; k < numEntries; ++k) {
        final double coefficient = column.entryCoefficient(k);
        final double product = dualRay[column.entryRow(k)] * coefficient;
        dot += product;
        absDot += Math.abs(product);
        l1Norm += Math.abs(coefficient);
      }
      final double violation = fixedStatus[col] == VariableStatus.AT_LOWER_BOUND ? -dot : dot;
      if (violation > tolerance * absDot + RAY_NOISE_FACTOR * rayNorm * l1Norm) {
        violatingCols.add(col, violation * colInverseNorm[col]);
      }
    }
    advancePricingTime(operations);
    return true;
  }

  private void advancePricingTime(long operations) {
    final double time = PRICING_DETERMINISTIC_TIME_SCALE * operations;
    timeLimit.advanceDeterministicTime(time);
    pricingDeterministicTime += time;
  }

  /**
   * Evicts columns at their inactive bound with a clearly positive reduced cost, the largest first,
   * down to <code>targetSize</code> columns, adds the new columns, and warm-starts the simplex on the
   * rebuilt sub-problem. Evicting such columns keeps the current basis primal feasible. Returns false
   * if there is nothing to evict.
   */
  private boolean evictAndRebuild(long targetSize, int[] newCols) {
    final long maxEvictions = numWorkingCols - targetSize;
    if (maxEvictions <= 0) {
      return false;
    }
    final double[] obj = lp.objectiveCoefficients();
    final ScoredColumns evictable = new ScoredColumns();
    for (int subCol = 0; subCol < numWorkingCols; ++subCol) {
      final int col = workingCols[subCol];
      final VariableStatus status = subSimplex.getVariableStatus(subCol);
      if (status == VariableStatus.FREE || status != fixedStatus[col]) {
        continue;
      }
      final double reducedCost = optimizationSign * subSimplex.getReducedCost(subCol);
      final double slack = status == VariableStatus.AT_LOWER_BOUND ? reducedCost : -reducedCost;
      if (slack > parameters.getSiftingEvictionReducedCostThreshold()
          * Math.max(1.0, Math.abs(obj[col]))) {
        evictable.add(subCol, slack);
      }
    }
    if (evictable.size == 0) {
      return false;
    }
    evictable.keepBest((int) Math.min(maxEvictions, evictable.size), true);
    for (int i = 0; i < evictable.size; ++i) {
      inWorkingSet[workingCols[evictable.cols[i]]] = false;
    }

    // retained columns and the slacks keep their status, so the basis is unchanged
    final VariableStatus[] oldStatuses = subSimplex.getState().statuses;
    final int numKept = numWorkingCols - evictable.size;
    final VariableStatus[] statuses = new VariableStatus[numKept + newCols.length + numRows];
    System.arraycopy(oldStatuses, numWorkingCols, statuses, numKept + newCols.length, numRows);
    int n = 0;
    for (int subCol = 0; subCol < numWorkingCols; ++subCol) {
      if (inWorkingSet[workingCols[subCol]]) {
        statuses[n] = oldStatuses[subCol];
        workingCols[n++] = workingCols[subCol];
      }
    }
    numWorkingCols = n;
    for (int col : newCols) {
      statuses[numWorkingCols] = fixedStatus[col];
      addWorkingCol(col);
    }
    rebuildSubLp();
    subSimplex.loadStateForNextSolve(new BasisState(statuses));
    return true;
  }

  private Result finished(int round, ProblemStatus status) {
    logger.log("Sifting finished in ", round + 1, " rounds (", status, ", final working set: ",
        numWorkingCols, "/", numCols, ", total iterations: ", totalIterations, ").");
    return expandSolution(status);
  }

  private GlopParameters subProblemParameters(boolean usePrimal) {
    final GlopParameters subParameters = parameters.copy();
    subParameters.setUseSifting(GlopParameters.SolverBehavior.NEVER_DO);
    subParameters.setUseDualSimplex(!usePrimal);
    if (usePrimal) {
      subParameters.setFeasibilityRule(GlopParameters.PricingRule.DEVEX);
      subParameters.setOptimizationRule(GlopParameters.PricingRule.DEVEX);
    }
    if (parameters.getMaxNumberOfIterations() >= 0) {
      subParameters
          .setMaxNumberOfIterations(parameters.getMaxNumberOfIterations() - totalIterations);
    }
    return subParameters;
  }

  private Result solve() {
    if (!initializeColumnShifts()) {
      return giveUp();
    }
    selectInitialWorkingSet();
    rebuildSubLp();
    subSimplex.setLogger(new SolverLogger());
    logger.log("Starting sifting on ", numRows, "x", numCols, " LP (initial working set: ",
        numWorkingCols, " columns).");

    // Half of the tighter tolerance, so that the excluded columns stay dual feasible after the
    // postsolve and the unscaling of the objective.
    final double objectiveScale = Math.max(1.0, Math.abs(lp.objectiveScalingFactor()));
    final double pricingTolerance = Math.max(MIN_PRICING_TOLERANCE,
        Math.min(parameters.getDualFeasibilityTolerance(),
            parameters.getSolutionFeasibilityTolerance()) * 0.5 / objectiveScale);

    final int maxColsToAdd = Math.max(1, numRows / 2);
    final long evictionTriggerSize = 6L * numRows;
    final long evictionTargetSize = 3L * numRows;
    final long maxWorkingSetSize = 3L * numCols / 4;
    final int maxRounds = Math.max(1, parameters.getSiftingMaxRounds());

    int numCompactions = 0;
    double lastEvictionObjective = LpTypes.INFINITY;
    for (int round = 0; round < maxRounds; ++round) {
      if (limitReached()) {
        return interrupted();
      }
      subSimplex.setParameters(subProblemParameters(round > 0));
      final boolean solved = subSimplex.solve(subLp, timeLimit).ok();
      final ProblemStatus status =
          solved ? subSimplex.getProblemStatus() : ProblemStatus.ABNORMAL;
      totalIterations += subSimplex.getNumberOfIterations();

      violatingCols.clear();
      switch (status) {
        case PRIMAL_UNBOUNDED:
        case DUAL_INFEASIBLE:
          return finished(round, status);
        case PRIMAL_FEASIBLE:
          // also feasible for the full problem, the excluded columns are at a bound
          return expandSolution(status);
        case INIT:
        case DUAL_FEASIBLE:
          // says nothing about the reduced costs of the excluded columns
          return interrupted();
        case OPTIMAL:
          priceForOptimality(pricingTolerance);
          break;
        case PRIMAL_INFEASIBLE:
        case DUAL_UNBOUNDED:
          if (!priceWithDualRay(subSimplex.getDualRay())) {
            return giveUp();
          }
          break;
        default:
          logger.log("Sifting sub-LP returned ", status,
              "; falling back to full RevisedSimplex.");
          return giveUp();
      }
      if (violatingCols.size == 0) {
        return finished(round, status);
      }
      if (status == ProblemStatus.OPTIMAL) {
        lastFeasibleSolution = expandSolution(ProblemStatus.PRIMAL_FEASIBLE).solution;
      }

      violatingCols.keepBest(maxColsToAdd, true);
      final int[] colsToAdd = violatingCols.sortedColumns();
      final long nextSize = (long) numWorkingCols + colsToAdd.length;
      if (status == ProblemStatus.OPTIMAL && numCompactions < MAX_COMPACTIONS
          && nextSize > evictionTriggerSize) {
        // evict only after a strict improvement of the objective, against cycling
        final double scaling =
            lp.objectiveScalingFactor() != 0.0 ? lp.objectiveScalingFactor() : 1.0;
        final double objective = optimizationSign / scaling * subSimplex.getObjectiveValue();
        final boolean improved = numCompactions == 0
            || objective < lastEvictionObjective - parameters.getDualFeasibilityTolerance()
                * Math.max(1.0, Math.abs(lastEvictionObjective));
        if (improved && evictAndRebuild(evictionTargetSize, colsToAdd)) {
          ++numCompactions;
          lastEvictionObjective = objective;
          continue;
        }
      }
      if (nextSize > maxWorkingSetSize) {
        logger.log("Sifting working set exceeded ", maxWorkingSetSize, "/", numCols,
            " columns; falling back to full RevisedSimplex.");
        return giveUp();
      }
      final int first = numWorkingCols;
      for (int col : colsToAdd) {
        addWorkingCol(col);
      }
      appendColumnsToSubLp(first);
    }
    logger.log("Sifting reached ", maxRounds,
        " rounds; falling back to full RevisedSimplex.");
    return giveUp();
  }
}
