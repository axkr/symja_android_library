package org.matheclipse.core.builtin;

import java.util.Arrays;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.EigenDecompositionSymmetric;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.SingularValueDecomposition;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ControlDesign.Design;
import org.matheclipse.core.builtin.ControlDesign.Failure;
import org.matheclipse.core.builtin.ControlDesign.Linear;
import org.matheclipse.core.builtin.ControlDesign.Parts;
import org.matheclipse.core.builtin.ControlSystems.Block;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * The structure of state-space models: their Gramians ({@link S#ControllabilityGramian},
 * {@link S#ObservabilityGramian}), other coordinates for their states
 * ({@link S#StateSpaceTransform}, {@link S#JordanModelDecomposition},
 * {@link S#InternallyBalancedDecomposition}), the parts which the inputs reach or the outputs show
 * ({@link S#ControllableDecomposition}, {@link S#ObservableDecomposition},
 * {@link S#MinimalStateSpaceModel}), parts with given numbers ({@link S#SystemsModelExtract},
 * {@link S#SystemsModelDelete}) and the response of the states ({@link S#StateResponse}).
 *
 * <p>
 * A transformation <code>x = p.z</code> of the states comes with a matrix <code>q</code> by which the
 * equations <code>e.x' = a.x + b.u</code> are multiplied. Without a descriptor matrix <code>e</code>
 * it is the inverse of <code>p</code>, or the pseudoinverse if <code>p</code> has fewer columns than
 * rows.
 */
final class StateSpaceStructure {

  static void initialize() {
    S.ControllabilityGramian.setEvaluator(new Gramian(true));
    S.ObservabilityGramian.setEvaluator(new Gramian(false));
    S.StateSpaceTransform.setEvaluator(new StateSpaceTransform());
    S.ControllableDecomposition.setEvaluator(new Decomposition(true));
    S.ObservableDecomposition.setEvaluator(new Decomposition(false));
    S.MinimalStateSpaceModel.setEvaluator(new MinimalStateSpaceModel());
    S.JordanModelDecomposition.setEvaluator(new JordanModelDecomposition());
    S.InternallyBalancedDecomposition.setEvaluator(new InternallyBalancedDecomposition());
    S.SystemsModelExtract.setEvaluator(new SystemsModelExtract(true));
    S.SystemsModelDelete.setEvaluator(new SystemsModelExtract(false));
    S.StateResponse.setEvaluator(new StateResponse());
  }

  /** The relative size of a number which is 0 except for rounding errors. */
  private static final double TOLERANCE = 1.0e-10;

  /** The relative size of the rounding errors in the product of a few matrices. */
  private static final double ROUNDING = 1.0e-13;

  /**
   * The relative size of a Hankel singular value which may be 0: it is computed from square roots of
   * eigenvalues, whose rounding errors are square roots, too.
   */
  private static final double HANKEL_TOLERANCE = 1.0e-7;

  // ------------------------------------------------------------------------------- models

  /** The matrices of a model, which must not be nonlinear or have delays. */
  private static Linear linear(IExpr model) throws Failure {
    if (NonlinearStateSpace.isModel(model)) {
      throw new Failure("nonlinear models aren't supported");
    }
    Linear result = Linear.of(model);
    if (result == null) {
      throw new Failure("not a state-space model: " + model);
    }
    if (ControlDesign.any(x -> x.isAST(S.SystemsModelDelay), result.a, result.b, result.c, result.d,
        result.e)) {
      throw new Failure("models with delays aren't supported");
    }
    return result;
  }

  private static IAST optionsOf(IExpr model) {
    return F.mapRange(2, model.size(), i -> ((IAST) model).get(i));
  }

  /** The options without the names of the states, which a transformation replaces by other ones. */
  private static IAST optionsWithoutStates(IExpr model) {
    return withoutStateNames(optionsOf(model));
  }

  static IAST withoutStateNames(IAST options) {
    return options.map(option -> {
      if (option.isRuleAST() && option.first().equals(S.SystemsModelLabels)
          && option.second().isList3()) {
        return F.Rule(S.SystemsModelLabels, ((IAST) option.second()).setAtCopy(3, S.None));
      }
      return option;
    });
  }

  private static boolean isDiscrete(IExpr model) {
    return ControlSystems.isDiscrete((IAST) model);
  }

  /** The conjugated transposed matrix, where the symbols stand for real numbers. */
  private static Block adjoint(Block m, EvalEngine engine) {
    return m.transpose()
        .map(x -> x.isNumericFunction(true) && !x.isReal() && !x.isRealResult()
            ? engine.evaluate(F.Conjugate(x))
            : x);
  }

  private static Linear dual(Linear m, EvalEngine engine) {
    return new Linear(adjoint(m.a, engine), adjoint(m.c, engine), adjoint(m.b, engine),
        adjoint(m.d, engine), m.e == null ? null : adjoint(m.e, engine));
  }

  // --------------------------------------------------------------------------- transformations

  /** <code>q.e.p, q.a.p, q.b, c.p, d</code>; without a descriptor matrix <code>q.p == 1</code>. */
  private static Linear transformed(Linear m, Block p, Block q, EvalEngine engine) throws Failure {
    return new Linear(tidy(engine, q, m.a, p), tidy(engine, q, m.b), tidy(engine, m.c, p), m.d,
        m.e == null ? null : tidy(engine, q, m.e, p));
  }

  private static Block tidy(EvalEngine engine, Block... factors) throws Failure {
    return ControlDesign.dot(engine, factors);
  }

  private static IExpr model(Linear m, IAST options) {
    return ControlDesign.model(m.a, m.b, m.c, m.d, m.e, options);
  }

  /** The inverse of <code>p</code>, or <code>Inverse(p*.p).p*</code> for independent columns. */
  private static Block leftInverse(Block p, EvalEngine engine) throws Failure {
    if (p.rows == p.cols) {
      return ControlDesign.inverse(p, "the transformation of the states", engine);
    }
    if (p.rows < p.cols) {
      throw new Failure("the transformation has more columns than the model has states");
    }
    if (p.cols == 0) {
      return Block.zero(0, p.rows);
    }
    // inexact columns of very different size would make the product nearly singular
    Block scale = null;
    RealMatrix numbers = ControlDesign.isInexact(p) ? ControlDesign.real(p) : null;
    if (numbers != null) {
      scale = Block.zero(p.cols, p.cols);
      for (int j = 0; j < p.cols; j++) {
        double size = numbers.getColumnVector(j).getLInfNorm();
        scale.e[j][j] = size == 0.0 ? F.C1 : F.num(Math.scalb(1.0, -Math.getExponent(size)));
      }
      p = tidy(engine, p, scale);
    }
    Block adjoint = adjoint(p, engine);
    Block result = tidy(engine, ControlDesign.inverse(tidy(engine, adjoint, p),
        "the product of the transformation with its transpose", engine), adjoint);
    return scale == null ? result : tidy(engine, scale, result);
  }

  /**
   * <code>StateSpaceTransform(sys, p)</code> - the model for the states <code>z</code> with
   * <code>x = p.z</code>; <code>StateSpaceTransform(sys, {p, q})</code> with the matrix
   * <code>q</code> by which the equations are multiplied. One of them may be <code>Automatic</code>.
   * Rules <code>{{x1->p1(z), ...}, {z1->q1(x), ...}}</code> give a nonlinear transformation.
   */
  private static final class StateSpaceTransform extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (ControlDesign.positional(ast) != 2) {
        return F.NIL;
      }
      final IExpr system = ast.arg1();
      IExpr p = ast.arg2();
      IExpr q = S.Automatic;
      if (isPair(p)) {
        q = p.second();
        p = p.first();
      }
      if (hasRules(p) || hasRules(q) || NonlinearStateSpace.isModel(system)) {
        IExpr result = NonlinearStateSpace.transform(system, p, q, engine);
        if (result.isNIL()) {
          throw new Failure("not a transformation of the states: " + ast.arg2());
        }
        return result;
      }
      Linear model = linear(system);
      for (int i = 3; i < ast.size(); i++) {
        if (ast.get(i).first().toString().equalsIgnoreCase("DescriptorStateSpace")
            && ast.get(i).second().isTrue() && model.e == null) {
          model = new Linear(model.a, model.b, model.c, model.d, Block.identity(model.states()));
        }
      }
      final int n = model.states();
      Block pm = p.equals(S.Automatic) ? null : ControlDesign.block(p, "the transformation");
      Block qm = q.equals(S.Automatic) ? null : ControlDesign.block(q, "the transformation");
      if (pm == null && qm == null) {
        return F.NIL;
      }
      final boolean isPair = pm != null && qm != null;
      if (pm == null) {
        pm = model.e != null ? Block.identity(n) : leftInverse(qm, engine);
      } else if (qm == null) {
        qm = model.e != null ? Block.identity(n) : leftInverse(pm, engine);
      }
      if (pm.rows != n || qm.cols != n || pm.cols != qm.rows) {
        throw new Failure("the dimensions " + pm.rows + " x " + pm.cols + " and " + qm.rows + " x "
            + qm.cols + " of the transformation don't fit to " + n + " states");
      }
      if (isPair && model.e == null && !isIdentity(tidy(engine, qm, pm), engine)) {
        // the equations x' = a.x + b.u become q.p.z' = q.a.p.z + q.b.u
        model = new Linear(model.a, model.b, model.c, model.d, Block.identity(n));
      }
      return model(transformed(model, pm, qm, engine), optionsWithoutStates(system));
    }

    private static boolean isIdentity(Block m, EvalEngine engine) {
      Block difference = ControlDesign.minus(m, Block.identity(m.rows), engine);
      return Arrays.stream(difference.e).flatMap(Arrays::stream)
          .allMatch(x -> x.isInexactNumber() ? x.evalfc().norm() <= TOLERANCE
              : engine.evaluate(F.PossibleZeroQ(x)).isTrue());
    }

    /** Whether it is <code>{p, q}</code> and not a matrix with two rows. */
    private static boolean isPair(IExpr expr) {
      return expr.isList2() && ((IAST) expr).exists(
          x -> x.equals(S.Automatic) || x.isMatrix(false) != null || hasRules(x));
    }

    private static boolean hasRules(IExpr expr) {
      return expr.isList() && expr.argSize() > 0 && (((IAST) expr).forAll(x -> x.isRuleAST()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  // --------------------------------------------------------------------------------- Gramians

  /** <code>x</code> with <code>a.x + x.a* == -w</code> or <code>a.x.a* - x == -w</code>. */
  private static Block lyapunov(Block a, Block w, boolean isDiscrete, EvalEngine engine)
      throws Failure {
    if (a.rows == 0) {
      return a;
    }
    if (!ControlDesign.isStable(a, isDiscrete, engine)) {
      throw new Failure("the model isn't asymptotically stable");
    }
    IExpr solution = engine.evaluate(F.ternaryAST3(
        isDiscrete ? S.DiscreteLyapunovSolve : S.LyapunovSolve, a.toList(),
        adjoint(a, engine).toList(), w.negate(engine).toList()));
    Block result = Block.of(solution);
    if (result == null) {
      throw new Failure("the Lyapunov equation of the model has no solution");
    }
    return ControlDesign.symmetric(ControlDesign.together(result, engine), engine);
  }

  /** The controllability Gramian of a model without a descriptor matrix. */
  private static Block gramian(Block a, Block b, boolean isDiscrete, EvalEngine engine)
      throws Failure {
    return lyapunov(a, tidy(engine, b, adjoint(b, engine)), isDiscrete, engine);
  }

  /** The sum of <code>n^k.b.b*.n*^k</code> for a nilpotent matrix <code>n</code>. */
  private static Block fastGramian(Block n, Block b, EvalEngine engine) throws Failure {
    Block sum = Block.zero(n.rows, n.rows);
    Block power = b;
    for (int k = 0; k < n.rows; k++) {
      sum = sum.plus(tidy(engine, power, adjoint(power, engine)), engine);
      power = tidy(engine, n, power);
    }
    return ControlDesign.together(sum, engine);
  }

  /**
   * <code>ControllabilityGramian(sys)</code> - the integral of <code>E^(a*t).b.b*.E^(a**t)</code> from
   * 0 to infinity, or the sum of <code>a^k.b.b*.a*^k</code>;
   * <code>ObservabilityGramian(sys)</code> - the one of the transposed model. With a descriptor matrix
   * there are two of them, for the slow and for the fast part of the states.
   */
  private static final class Gramian extends Design {
    private final boolean isControllability;

    Gramian(boolean isControllability) {
      this.isControllability = isControllability;
    }

    @Override
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      Linear model = linear(ast.arg1());
      if (model.states() == 0) {
        throw new Failure("the model has no states");
      }
      boolean isDiscrete = isDiscrete(ast.arg1());
      if (!isControllability) {
        model = dual(model, engine);
      }
      if (model.e == null) {
        return gramian(model.a, model.b, isDiscrete, engine).toList();
      }
      Parts parts = Parts.of(model.a, model.b, model.e, engine);
      final int slow = parts.as.rows;
      Block ts = parts.t.columns(ControlDesign.all(slow));
      Block tf = parts.t.columns(ControlDesign.without(model.states(), ControlDesign.all(slow)));
      Block ws = gramian(parts.as, parts.bs, isDiscrete, engine);
      Block wf = fastGramian(parts.n, parts.bf, engine);
      return F.List(tidy(engine, ts, ws, adjoint(ts, engine)).toList(),
          tidy(engine, tf, wf, adjoint(tf, engine)).toList());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  // --------------------------------------------------------------------------- decompositions

  /**
   * A basis of the columns of a matrix, in which the rows with the numbers <code>pivots</code> are
   * those of the identity matrix.
   */
  private static final class Basis {
    final Block columns;
    final int[] pivots;

    private Basis(Block columns, int[] pivots) {
      this.columns = columns;
      this.pivots = pivots;
    }

    static Basis of(Block m, EvalEngine engine) throws Failure {
      return of(m, -1, engine);
    }

    /**
     * @param known the number of independent columns, <code>-1</code> if it isn't known. If it is,
     *        the size of a column doesn't matter
     */
    static Basis of(Block m, int known, EvalEngine engine) throws Failure {
      if (m.rows == 0 || m.cols == 0) {
        return new Basis(Block.zero(m.rows, 0), new int[0]);
      }
      if (ControlDesign.isInexact(m)) {
        RealMatrix numbers = ControlDesign.real(m);
        if (numbers != null) {
          return numeric(numbers, known);
        }
      }
      IExpr reduced = engine.evaluate(F.RowReduce(m.transpose().toList()));
      Block rows = ControlDesign.block(reduced, "the reduced matrix");
      int[] pivots = new int[rows.rows];
      int rank = 0;
      for (IExpr[] row : rows.e) {
        int k = IntStream.range(0, row.length).filter(j -> !row[j].isPossibleZero(false))
            .findFirst().orElse(-1);
        if (k >= 0) {
          pivots[rank++] = k + 1;
        }
      }
      return new Basis(ControlDesign.together(rows.rows(ControlDesign.all(rank)).transpose(), engine),
          Arrays.copyOf(pivots, rank));
    }

    /** The elimination with the largest remaining element, which bounds the rounding errors. */
    private static Basis numeric(RealMatrix m, int known) {
      final double[][] rows = m.transpose().getData();
      final int n = m.getRowDimension();
      for (int i = 0; i < rows.length && known >= 0; i++) {
        normalize(rows[i], Arrays.stream(rows[i]).map(Math::abs).max().orElse(0.0));
      }
      int rank = 0;
      int[] pivots = new int[Math.min(n, rows.length)];
      double largest = 0.0;
      while (rank < pivots.length) {
        int row = -1;
        int column = -1;
        double best = 0.0;
        for (int i = rank; i < rows.length; i++) {
          for (int j = 0; j < n; j++) {
            if (Math.abs(rows[i][j]) > best) {
              best = Math.abs(rows[i][j]);
              row = i;
              column = j;
            }
          }
        }
        largest = Math.max(largest, best);
        if (known >= 0 ? rank == known || best == 0.0 : best <= TOLERANCE * largest) {
          break;
        }
        double[] pivotRow = rows[row];
        rows[row] = rows[rank];
        rows[rank] = pivotRow;
        final double pivot = pivotRow[column];
        for (int j = 0; j < n; j++) {
          pivotRow[j] = j == column ? 1.0 : pivotRow[j] / pivot;
        }
        for (int i = 0; i < rows.length; i++) {
          final double factor = i == rank ? 0.0 : rows[i][column];
          for (int j = 0; j < n && factor != 0.0; j++) {
            rows[i][j] = j == column ? 0.0 : rows[i][j] - factor * pivotRow[j];
          }
        }
        pivots[rank++] = column + 1;
      }
      // in the order of the states
      final int count = rank;
      Integer[] order = IntStream.range(0, count).boxed().toArray(Integer[]::new);
      Arrays.sort(order, (i, k) -> Integer.compare(pivots[i], pivots[k]));
      Block columns = Block.zero(n, count);
      int[] sorted = new int[count];
      for (int k = 0; k < count; k++) {
        sorted[k] = pivots[order[k]];
        for (int i = 0; i < n; i++) {
          double x = rows[order[k]][i];
          columns.e[i][k] = x == 0.0 || x == 1.0 ? F.ZZ((int) x) : F.num(x);
        }
      }
      return new Basis(columns, sorted);
    }

    private static void normalize(double[] vector, double size) {
      for (int j = 0; j < vector.length && size > 0.0; j++) {
        vector[j] /= size;
      }
    }

    /**
     * The smallest space with the columns of <code>b</code> which <code>a</code> maps into itself.
     *
     * @param c the matrix of the outputs, which helps to find the units of the states
     */
    static Basis reachable(Block a, Block b, Block c, EvalEngine engine) throws Failure {
      if (ControlDesign.isInexact(a, b)) {
        RealMatrix an = ControlDesign.real(a);
        RealMatrix bn = ControlDesign.real(b);
        if (an != null && bn != null) {
          return reachable(an, bn, ControlDesign.real(c));
        }
      }
      Basis basis = of(b, engine);
      while (basis.pivots.length < a.rows) {
        engine.checkTimeLimit();
        Basis next = of(ControlDesign.row(basis.columns, tidy(engine, a, basis.columns)), engine);
        // rounding errors may make the rank smaller
        if (next.pivots.length <= basis.pivots.length) {
          return basis;
        }
        basis = next;
      }
      return basis;
    }

    /**
     * The same for machine numbers. The states have other units for the decision whether a vector
     * depends on the other ones, and its size is compared with the terms it is the sum of.
     */
    private static Basis reachable(RealMatrix a, RealMatrix b, RealMatrix c) {
      final int n = a.getRowDimension();
      final double[] units = units(a, b, c);
      RealMatrix scaled = MatrixUtils.createRealMatrix(n, n);
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          scaled.setEntry(i, j, a.getEntry(i, j) * units[j] / units[i]);
        }
      }
      RealMatrix inputs = b.copy();
      for (int j = 0; j < b.getColumnDimension(); j++) {
        double[] column = b.getColumn(j);
        for (int i = 0; i < n; i++) {
          column[i] /= units[i];
        }
        normalize(column, Arrays.stream(column).map(Math::abs).max().orElse(0.0));
        inputs.setColumn(j, column);
      }
      RealMatrix sizes = ControlDesign.absolute(scaled);
      Basis basis = numeric(inputs, -1).withoutRoundingErrors();
      while (basis.size() > 0 && basis.size() < n) {
        RealMatrix known = ControlDesign.real(basis.columns);
        RealMatrix images = scaled.multiply(known);
        RealMatrix terms = sizes.multiply(ControlDesign.absolute(known));
        final int size = basis.size();
        RealMatrix all = MatrixUtils.createRealMatrix(n, 2 * size);
        all.setSubMatrix(known.getData(), 0, 0);
        for (int j = 0; j < size; j++) {
          double[] image = images.getColumn(j);
          normalize(image, terms.getColumnVector(j).getLInfNorm());
          all.setColumn(size + j, image);
        }
        Basis next = numeric(all, -1).withoutRoundingErrors();
        // rounding errors may make the rank smaller
        if (next.size() <= size) {
          break;
        }
        basis = next;
      }
      for (int k = 0; k < basis.size(); k++) {
        final double unit = units[basis.pivots[k] - 1];
        for (int i = 0; i < n; i++) {
          if (units[i] != unit && !basis.columns.e[i][k].isZero()) {
            basis.columns.e[i][k] = F.num(basis.columns.e[i][k].evalf() * units[i] / unit);
          }
        }
      }
      return basis;
    }

    /**
     * Without the elements which are very small in their column. Otherwise a matrix which maps the
     * column to 0 would give a vector of rounding errors only.
     */
    private Basis withoutRoundingErrors() {
      RealMatrix numbers = ControlDesign.real(columns);
      for (int k = 0; numbers != null && k < columns.cols; k++) {
        final double limit = 10 * ROUNDING * numbers.getColumnVector(k).getLInfNorm();
        for (int i = 0; i < columns.rows; i++) {
          if (Math.abs(numbers.getEntry(i, k)) <= limit) {
            columns.e[i][k] = F.C0;
          }
        }
      }
      return this;
    }

    /**
     * The units of the states, powers of 2, for which the numbers in the row and in the column of a
     * state have about the same size in <code>{{a, b}, {c, 0}}</code>. Rounding errors, which are very
     * small in their row and in their column, don't count.
     *
     * @param c the matrix of the outputs, or <code>null</code>
     */
    private static double[] units(RealMatrix a, RealMatrix b, RealMatrix c) {
      final int n = a.getRowDimension();
      final int inputs = b.getColumnDimension();
      RealMatrix m = MatrixUtils.createRealMatrix(n + (c == null ? 0 : c.getRowDimension()),
          n + inputs);
      m.setSubMatrix(a.getData(), 0, 0);
      m.setSubMatrix(b.getData(), 0, n);
      if (c != null) {
        m.setSubMatrix(c.getData(), n, 0);
      }
      final double[][] size = ControlDesign.absolute(m).getData();
      final double[] largest = new double[n + inputs];
      for (double[] row : size) {
        for (int j = 0; j < row.length; j++) {
          largest[j] = Math.max(largest[j], row[j]);
        }
      }
      for (double[] row : size) {
        final double limit = ROUNDING * Arrays.stream(row).max().orElse(0.0);
        for (int j = 0; j < row.length; j++) {
          if (row[j] <= limit && row[j] <= ROUNDING * largest[j]) {
            row[j] = 0.0;
          }
        }
      }
      final double[] units = new double[n];
      Arrays.fill(units, 1.0);
      boolean isChanged = true;
      for (int k = 0; k < 100 && isChanged; k++) {
        isChanged = false;
        for (int i = 0; i < n; i++) {
          double row = 0.0;
          double column = 0.0;
          for (int j = 0; j < n + inputs; j++) {
            row += j == i ? 0.0 : size[i][j];
          }
          for (int j = 0; j < size.length; j++) {
            column += j == i ? 0.0 : size[j][i];
          }
          if (row == 0.0) {
            continue;
          }
          // nothing depends on a state with an empty column, its unit is the one of its row
          final int exponent = column == 0.0 ? Math.getExponent(row)
              : (int) Math.rint((Math.getExponent(row) - Math.getExponent(column)) / 2.0);
          final double unit = Math.scalb(1.0, exponent);
          if (exponent != 0
              && (column == 0.0 || row / unit + column * unit < 0.95 * (row + column))) {
            isChanged = true;
            units[i] *= unit;
            for (int j = 0; j < n + inputs; j++) {
              size[i][j] /= unit;
            }
            for (int j = 0; j < size.length; j++) {
              size[j][i] *= unit;
            }
          }
        }
      }
      return units;
    }

    int size() {
      return pivots.length;
    }

    /** A matrix <code>q</code> with <code>q.columns == 1</code>. */
    Block selection() {
      return Block.identity(columns.rows).rows(pivots);
    }
  }

  /** The matrices <code>{p, q}</code> which reduce a model to the part which the inputs reach. */
  private static Block[] controllable(Linear m, EvalEngine engine) throws Failure {
    if (m.e == null) {
      // a maps the space into itself, so that each left inverse gives the same model
      Basis basis = Basis.reachable(m.a, m.b, m.c, engine);
      return new Block[] {basis.columns, basis.selection()};
    }
    Parts parts = Parts.of(m.a, m.b, m.e, engine);
    int[] slowStates = ControlDesign.all(parts.as.rows);
    Block c = tidy(engine, m.c, parts.t);
    Block slow =
        Basis.reachable(parts.as, parts.bs, c.columns(slowStates), engine).columns;
    Block fast = Basis.reachable(parts.n, parts.bf,
        c.columns(ControlDesign.without(m.states(), slowStates)), engine).columns;
    Basis states = Basis.of(tidy(engine, parts.t, ControlDesign.diagonal(slow, fast)),
        slow.cols + fast.cols, engine);
    // the equations e.x' = a.x + b.u for these states lie in the space of (mu*e - a).p
    Block image = tidy(engine, m.a, states.columns);
    if (parts.shift != null) {
      final IExpr mu = parts.shift;
      image = ControlDesign.minus(
          tidy(engine, m.e.map(x -> engine.evaluate(F.Times(mu, x))), states.columns), image,
          engine);
    } else {
      image = tidy(engine, m.e, states.columns);
    }
    return new Block[] {states.columns, Basis.of(image, states.size(), engine).selection()};
  }

  /** The matrices <code>{p, q}</code> which reduce a model to the part which the outputs show. */
  private static Block[] observable(Linear m, EvalEngine engine) throws Failure {
    Linear dual = dual(m, engine);
    if (m.e == null) {
      Block p = Basis.reachable(dual.a, dual.b, dual.c, engine).columns;
      return new Block[] {p, leftInverse(p, engine)};
    }
    Block[] transformation = controllable(dual, engine);
    return new Block[] {adjoint(transformation[1], engine), adjoint(transformation[0], engine)};
  }

  private static Linear reduced(Linear m, Block[] transformation, EvalEngine engine)
      throws Failure {
    if (transformation[0].cols == m.states() && m.e == null) {
      return m;
    }
    Block p = transformation[0];
    Block q = transformation[1];
    Linear result = transformed(m, p, q, engine);
    return new Linear(ControlDesign.withoutRoundingErrors(result.a, ROUNDING, q, m.a, p),
        ControlDesign.withoutRoundingErrors(result.b, ROUNDING, q, m.b),
        ControlDesign.withoutRoundingErrors(result.c, ROUNDING, m.c, p), result.d,
        m.e == null ? null : ControlDesign.withoutRoundingErrors(result.e, ROUNDING, q, m.e, p));
  }

  private static void checkMethod(IAST ast) throws Failure {
    if (ControlDesign.method(ast, 2, "Matrix", "Distribution").equals("Distribution")) {
      throw new Failure("the method \"Distribution\" isn't supported");
    }
  }

  /**
   * <code>ControllableDecomposition(sys)</code> and <code>ObservableDecomposition(sys)</code> - the
   * transformation <code>p</code> and the model of the states which the inputs reach or the outputs
   * show. For a model with a descriptor matrix the transformation is <code>{p, q}</code>.
   */
  private static final class Decomposition extends Design {
    private final boolean isControllable;

    Decomposition(boolean isControllable) {
      this.isControllable = isControllable;
    }

    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (ControlDesign.positional(ast) != 1) {
        return F.NIL;
      }
      checkMethod(ast);
      Linear model = linear(ast.arg1());
      Block[] p = isControllable ? controllable(model, engine) : observable(model, engine);
      if (p[0].cols == 0) {
        throw new Failure(isControllable ? "the inputs don't change the states"
            : "the outputs don't depend on the states");
      }
      IExpr transformation =
          model.e == null ? p[0].toList() : F.List(p[0].toList(), p[1].toList());
      return F.List(transformation,
          model(reduced(model, p, engine), p[0].cols == model.states() && model.e == null
              ? optionsOf(ast.arg1())
              : optionsWithoutStates(ast.arg1())));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** <code>MinimalStateSpaceModel(sys)</code> - the part which is controllable and observable. */
  private static final class MinimalStateSpaceModel extends Design {
    @Override
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      Linear model = linear(ast.arg1());
      Linear result = reduced(model, controllable(model, engine), engine);
      if (result.states() > 0) {
        result = reduced(result, observable(result, engine), engine);
      }
      if (result.states() == 0) {
        result = new Linear(result.a, result.b, result.c, result.d, null);
      }
      return result.states() == model.states() && model.e == null ? ast.arg1()
          : model(result, optionsWithoutStates(ast.arg1()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>JordanModelDecomposition(sys)</code> - the transformation <code>p</code> and the model whose
   * matrix <code>a</code> has the Jordan normal form.
   */
  private static final class JordanModelDecomposition extends Design {
    @Override
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      Linear model = linear(ast.arg1()).standard(engine);
      if (model.states() == 0) {
        throw new Failure("the model has no states");
      }
      IExpr decomposition = engine.evaluate(F.unaryAST1(S.JordanDecomposition, model.a.toList()));
      if (!decomposition.isList2()) {
        throw new Failure("the matrix of the states has no known Jordan decomposition");
      }
      Block p = ControlDesign.block(decomposition.first(), "the similarity matrix");
      Block jordan = ControlDesign.block(decomposition.second(), "the Jordan matrix");
      return F.List(p.toList(),
          model(new Linear(jordan,
              tidy(engine, ControlDesign.inverse(p, "the similarity matrix", engine), model.b),
              tidy(engine, model.c, p), model.d, null), optionsWithoutStates(ast.arg1())));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * <code>InternallyBalancedDecomposition(sys)</code> - the transformation <code>p</code> and the
   * model for which the controllability and the observability Gramian are the same diagonal matrix.
   * The transformation is computed in machine precision, from the factors <code>wc == lc.lc*</code>,
   * <code>wo == lo.lo*</code> of the Gramians and the singular values <code>lo*.lc == u.s.v*</code>.
   */
  private static final class InternallyBalancedDecomposition extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      if (ControlDesign.positional(ast) != 1) {
        return F.NIL;
      }
      Linear model = linear(ast.arg1());
      if (model.states() == 0) {
        throw new Failure("the model has no states");
      }
      if (!ControlDesign.isNumeric(model.a, model.b, model.c, model.d, model.e)) {
        throw new Failure("the matrices of the model aren't numbers");
      }
      boolean isDiscrete = isDiscrete(ast.arg1());
      IAST options = optionsWithoutStates(ast.arg1());
      if (model.e == null) {
        Linear numbers = new Linear(ControlDesign.numbers(model.a, engine),
            ControlDesign.numbers(model.b, engine), ControlDesign.numbers(model.c, engine),
            ControlDesign.numbers(model.d, engine), null);
        Block[] p = balance(gramian(numbers.a, numbers.b, isDiscrete, engine),
            gramian(adjoint(numbers.a, engine), adjoint(numbers.c, engine), isDiscrete, engine));
        return F.List(p[0].toList(), model(transformed(numbers, p[0], p[1], engine), options));
      }
      Parts parts = Parts.of(model.a, model.b, model.e, engine);
      final int slow = parts.as.rows;
      int[] rows = ControlDesign.all(slow);
      int[] others = ControlDesign.without(model.states(), rows);
      Block c = ControlDesign.numbers(tidy(engine, model.c, parts.t), engine);
      Block as = ControlDesign.numbers(parts.as, engine);
      Block bs = ControlDesign.numbers(parts.bs, engine);
      Block n = ControlDesign.numbers(parts.n, engine);
      Block bf = ControlDesign.numbers(parts.bf, engine);
      Block[] ps = slow == 0 ? new Block[] {as, as}
          : balance(gramian(as, bs, isDiscrete, engine), gramian(adjoint(as, engine),
              adjoint(c.columns(rows), engine), isDiscrete, engine));
      Block[] pf = others.length == 0 ? new Block[] {n, n}
          : balance(fastGramian(n, bf, engine),
              fastGramian(adjoint(n, engine), adjoint(c.columns(others), engine), engine));
      Block p = tidy(engine, ControlDesign.numbers(parts.t, engine),
          ControlDesign.diagonal(ps[0], pf[0]));
      // the new matrices are e = {{1, 0}, {0, n}} and a = {{as, 0}, {0, 1}}
      Block e = ControlDesign.diagonal(Block.identity(slow), tidy(engine, pf[1], n, pf[0]));
      Block a =
          ControlDesign.diagonal(tidy(engine, ps[1], as, ps[0]), Block.identity(others.length));
      IExpr mu = parts.shift;
      Block q = mu == null
          ? ControlDesign.inverse(tidy(engine, model.e, p), "the descriptor matrix", engine)
          : tidy(engine, pencil(mu, e, a, engine), ControlDesign.inverse(
              tidy(engine, pencil(mu, model.e, model.a, engine), p), "the pencil", engine));
      Block b = ControlDesign.column(tidy(engine, ps[1], bs), tidy(engine, pf[1], bf));
      return F.List(F.List(p.toList(), q.toList()),
          ControlDesign.model(a, b, tidy(engine, model.c, p), model.d, e, options));
    }

    private static Block pencil(IExpr mu, Block e, Block a, EvalEngine engine) {
      return ControlDesign.minus(e.map(x -> engine.evaluate(F.Times(mu, x))), a, engine);
    }

    /** The matrices <code>{p, q}</code> for two Gramians. */
    private static Block[] balance(Block wc, Block wo) throws Failure {
      RealMatrix lc = root(wc);
      RealMatrix lo = root(wo);
      try {
        SingularValueDecomposition svd =
            new SingularValueDecomposition(lo.transpose().multiply(lc));
        double[] values = svd.getSingularValues();
        if (!(values[values.length - 1] > HANKEL_TOLERANCE * values[0])) {
          throw new Failure("the model isn't controllable and observable");
        }
        RealMatrix scale = MatrixUtils
            .createRealDiagonalMatrix(Arrays.stream(values).map(x -> 1 / Math.sqrt(x)).toArray());
        RealMatrix p = lc.multiply(svd.getV()).multiply(scale);
        RealMatrix q = scale.multiply(svd.getUT()).multiply(lo.transpose());
        // the largest element of each column is positive
        for (int j = 0; j < p.getColumnDimension(); j++) {
          double largest = 0.0;
          for (double x : p.getColumn(j)) {
            largest = Math.abs(x) > Math.abs(largest) * (1 + TOLERANCE) ? x : largest;
          }
          if (largest < 0) {
            p.setColumnVector(j, p.getColumnVector(j).mapMultiply(-1));
            q.setRowVector(j, q.getRowVector(j).mapMultiply(-1));
          }
        }
        return new Block[] {ControlDesign.block(p), ControlDesign.block(q)};
      } catch (MathRuntimeException noDecomposition) {
        throw new Failure("the Gramians of the model have no decomposition");
      }
    }

    /** A matrix <code>l</code> with <code>l.l* == m</code>. */
    private static RealMatrix root(Block m) throws Failure {
      RealMatrix numbers = ControlDesign.real(m);
      if (numbers == null) {
        throw new Failure("the matrices of the model aren't real numbers");
      }
      try {
        EigenDecompositionSymmetric eigen = new EigenDecompositionSymmetric(numbers);
        double[] roots = Arrays.stream(eigen.getEigenvalues())
            .map(x -> Math.sqrt(Math.max(x, 0.0))).toArray();
        return eigen.getV().multiply(MatrixUtils.createRealDiagonalMatrix(roots));
      } catch (MathRuntimeException noDecomposition) {
        throw new Failure("the Gramians of the model have no decomposition");
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  // ------------------------------------------------------------------------------ parts

  /**
   * <code>SystemsModelExtract(sys, in, out, states)</code> - the part of a model with the inputs,
   * outputs and states with these numbers; <code>SystemsModelDelete(sys, in, out, states)</code> - the
   * part without them.
   */
  private static final class SystemsModelExtract extends Design {
    private final boolean isExtract;

    SystemsModelExtract(boolean isExtract) {
      this.isExtract = isExtract;
    }

    @Override
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      final IExpr sys = ast.arg1();
      int[] dimensions;
      final boolean isTransferFunction = sys.isAST(S.TransferFunctionModel);
      if (isTransferFunction) {
        dimensions = TransferFunctionForms.dimensions(sys, engine);
      } else if (NonlinearStateSpace.isModel(sys)) {
        dimensions = NonlinearStateSpace.dimensions(sys, engine);
      } else {
        Linear model = Linear.of(sys);
        dimensions =
            model == null ? null : new int[] {model.states(), model.d.cols, model.d.rows};
      }
      if (dimensions == null) {
        throw new Failure("not a model: " + sys);
      }
      if (isTransferFunction && ast.argSize() == 4) {
        throw new Failure("a transfer function model has no states");
      }
      int[] inputs = selected(ast, 2, dimensions[1], "input");
      int[] outputs = selected(ast, 3, dimensions[2], "output");
      int[] states = selected(ast, 4, dimensions[0], "state");
      if (inputs.length == 0 || outputs.length == 0) {
        throw new Failure("no " + (inputs.length == 0 ? "inputs" : "outputs") + " are left");
      }
      if (isTransferFunction) {
        return withLabels(TransferFunctionForms.part(sys, outputs, inputs, engine), 3, inputs,
            outputs, states);
      }
      if (NonlinearStateSpace.isModel(sys)) {
        return withLabels(NonlinearStateSpace.part(sys, inputs, outputs, states, engine), 4, inputs,
            outputs, states);
      }
      Linear m = Linear.of(sys);
      Linear part = new Linear(m.a.rows(states).columns(states), m.b.rows(states).columns(inputs),
          m.c.rows(outputs).columns(states), m.d.rows(outputs).columns(inputs),
          m.e == null || states.length == 0 ? null : m.e.rows(states).columns(states));
      return withLabels(model(part, optionsOf(sys)), 2, inputs, outputs, states);
    }

    private int[] selected(IAST ast, int position, int count, String name) throws Failure {
      IExpr specification = position < ast.size() ? ast.get(position) : isExtract ? S.All : S.None;
      if (specification.isList() || specification.isInteger()) {
        IAST list = specification.makeList();
        // negative numbers count from the end
        specification = list.map(x -> {
          int k = x.toIntDefault();
          return k < 0 && k >= -count ? F.ZZ(count + 1 + k) : x;
        });
      }
      int[] numbers = ControlDesign.Plant.numbers(specification, count, name);
      return isExtract ? numbers : ControlDesign.without(count, numbers);
    }

    /** The model with the names of the inputs, outputs and states which are left. */
    private static IExpr withLabels(IExpr model, int first, int[]... numbers) {
      if (model.isNIL()) {
        return model;
      }
      IAST ast = (IAST) model;
      for (int i = first; i < ast.size(); i++) {
        IExpr option = ast.get(i);
        if (option.isRuleAST() && option.first().equals(S.SystemsModelLabels)
            && option.second().isList()) {
          IAST labels = (IAST) option.second();
          IASTAppendable result = F.ListAlloc(labels.argSize());
          for (int k = 1; k < labels.size(); k++) {
            IExpr names = labels.get(k);
            int[] selected = k <= numbers.length ? numbers[k - 1] : new int[0];
            boolean isList = names.isList()
                && Arrays.stream(selected).allMatch(j -> j <= names.argSize());
            result.append(isList
                ? F.mapRange(0, selected.length, j -> ((IAST) names).get(selected[j]))
                : names);
          }
          return ast.setAtCopy(i, F.Rule(S.SystemsModelLabels, result));
        }
      }
      return model;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_4;
    }
  }

  // ---------------------------------------------------------------------- the response

  /**
   * <code>StateResponse(sys, u, t)</code>, <code>StateResponse(sys, u, {t, tmin, tmax})</code> and
   * <code>StateResponse(sys, {u0, u1, ...})</code> - the states of a model for the input
   * <code>u</code>, which are 0 at the start. <code>{sys, x0}</code> gives other values for them.
   */
  private static final class StateResponse extends Design {
    @Override
    @AllowNIL
    IExpr design(IAST ast, EvalEngine engine) throws Failure {
      IExpr system = ast.arg1();
      IExpr start = F.NIL;
      if (system.isList() && (system.argSize() == 1 || system.argSize() == 2)) {
        start = system.argSize() == 2 ? system.second().makeList() : F.NIL;
        system = system.first();
      }
      IExpr spec = ast.isAST3() ? ast.arg3() : F.NIL;
      if (NonlinearStateSpace.isModel(system)) {
        int[] dimensions = NonlinearStateSpace.dimensions(system, engine);
        IExpr inputs = ast.arg2();
        if (dimensions != null && spec.isPresent() && (inputs.isList() || dimensions[1] == 1)) {
          inputs = allInputs(inputs.makeList(), dimensions[1]);
        }
        return response(NonlinearStateSpace.withStatesAsOutputs(system, engine), start, inputs,
            spec, engine);
      }
      Linear model = Linear.of(system);
      if (model == null) {
        throw new Failure("not a state-space model: " + system);
      }
      if (model.states() == 0) {
        return F.CEmptyList;
      }
      if (start.isPresent() && start.argSize() != model.states()) {
        throw new Failure("the model has " + model.states() + " states, but " + start.argSize()
            + " values for the start");
      }
      final int inputs = model.d.cols;
      IExpr u = ast.arg2();
      if (spec.isNIL()) {
        // samples of one input, or a list of samples for each input
        if (!u.isList() || u.argSize() == 0 || !isDiscrete(system)) {
          return F.NIL;
        }
        IAST samples = u.first().isList() ? (IAST) u : F.List(u);
        if (samples.argSize() != inputs) {
          return F.NIL;
        }
        u = samples;
      } else {
        if (!u.isList() && inputs > 1) {
          // one input after the other
          IASTAppendable responses = F.ListAlloc(inputs);
          for (int k = 1; k <= inputs; k++) {
            final int number = k;
            final IExpr input = u;
            IExpr response = response(system, model, start,
                F.mapRange(1, inputs + 1, j -> j == number ? input : F.C0), spec, engine);
            if (response.isNIL()) {
              return F.NIL;
            }
            responses.append(response);
          }
          return responses;
        }
        u = allInputs(u.makeList(), inputs);
      }
      return response(system, model, start, (IAST) u, spec, engine);
    }

    /** The functions for all the inputs, with 0 for the missing ones. */
    private static IAST allInputs(IAST list, int inputs) throws Failure {
      if (list.argSize() > inputs) {
        throw new Failure("the model has " + inputs + " inputs, but " + list.argSize()
            + " functions are given");
      }
      return F.mapRange(1, inputs + 1, j -> j < list.size() ? list.get(j) : F.C0);
    }

    private static @AllowNIL IExpr response(IExpr system, Linear model, IExpr start, IAST u,
        IExpr spec, EvalEngine engine) throws Failure {
      IAST options = optionsOf(system);
      if (ControlDesign.any(x -> x.isAST(S.SystemsModelDelay), model.a, model.b, model.e)) {
        if (start.isPresent()) {
          throw new Failure("values for the start of a model with delays aren't supported");
        }
        Linear states = new Linear(model.a, model.b, Block.identity(model.states()),
            Block.zero(model.states(), model.d.cols), model.e);
        return response(model(states, options), start, u, spec, engine);
      }
      Parts parts = Parts.of(model.a, model.b, model.e, engine);
      final int slow = parts.as.rows;
      int[] rows = ControlDesign.all(slow);
      Block ts = parts.t.columns(rows);
      Block tf = parts.t.columns(ControlDesign.without(model.states(), rows));
      IAST x0 = null;
      if (start.isPresent()) {
        IExpr values = ((IAST) start).map(x -> x.equals(S.Automatic) ? F.C0 : x);
        x0 = (IAST) tidy(engine, parts.ps, column((IAST) values)).transpose().toList();
        x0 = slow == 0 ? F.CEmptyList : (IAST) x0.first();
      }
      final boolean isDiscrete = isDiscrete(system);
      IExpr states;
      if (slow == 0) {
        states = null;
      } else if (isDiscrete) {
        states = sampled(parts.as, parts.bs, x0, u, spec, engine);
      } else {
        Linear standard = new Linear(parts.as, parts.bs, Block.identity(slow),
            Block.zero(slow, model.d.cols), null);
        states = response(model(standard, options), x0 == null ? F.NIL : x0, u, spec, engine);
      }
      if (states != null && !states.isList()) {
        return F.NIL;
      }
      if (model.e == null) {
        return states;
      }
      // xf = -bf.u - n.bf.u' - n.n.bf.u'' - ... with the later samples for the derivatives
      IExpr t = spec.isList() ? spec.first() : spec;
      boolean isSymbolic = spec.isPresent() && spec.isVariable();
      if (isDiscrete && !isSymbolic && tf.cols > 0) {
        throw new Failure("the samples of a model with a singular descriptor matrix aren't"
            + " supported");
      }
      Block fast = Block.zero(tf.cols, 1);
      Block power = parts.bf;
      for (int k = 0; k < tf.cols; k++) {
        final int order = k;
        Block derivatives = column(u.map(f -> engine.evaluate(isDiscrete
            ? F.subst(f, t, F.Plus(t, F.ZZ(order)))
            : F.D(f, F.List(t, F.ZZ(order))))));
        fast = ControlDesign.minus(fast, tidy(engine, power, derivatives), engine);
        power = tidy(engine, parts.n, power);
      }
      Block result = tidy(engine, tf, fast);
      if (states != null) {
        result = result.plus(tidy(engine, ts, column((IAST) states)), engine);
      }
      return result.transpose().toList().first();
    }

    private static Block column(IAST list) {
      Block result = Block.zero(list.argSize(), 1);
      for (int i = 0; i < result.rows; i++) {
        result.e[i][0] = list.get(i + 1);
      }
      return result;
    }

    private static @AllowNIL IExpr response(IExpr system, IExpr start, IExpr u, IExpr spec,
        EvalEngine engine) {
      IASTAppendable response = F.ast(S.OutputResponse);
      response.append(start.isPresent() ? F.List(system, start) : system);
      response.append(u);
      if (spec.isPresent()) {
        response.append(spec);
      }
      IExpr result = engine.evaluate(response);
      return result.isList() ? result : F.NIL;
    }

    /**
     * The states of a discrete-time model: for lists of samples, for the steps <code>{k, k0, k1}</code>
     * or, for a variable <code>k</code>, the sum
     * <code>a^k.x0 + Sum(a^(k-1-i).b.u(i), {i, 0, k-1})</code>.
     */
    private static @AllowNIL IExpr sampled(Block a, Block b, IAST x0, IAST u, IExpr spec,
        EvalEngine engine) throws Failure {
      final int n = a.rows;
      Block x = x0 == null ? Block.zero(n, 1) : column(x0);
      if (spec.isPresent() && spec.isVariable()) {
        return steps(a, b, x, u, spec, engine);
      }
      IntFunction<IExpr[]> input;
      final int length;
      if (spec.isNIL()) {
        length = u.first().argSize();
        if (!u.forAll(samples -> samples.isList() && samples.argSize() == length)) {
          return F.NIL;
        }
        input = k -> u.stream().map(samples -> ((IAST) samples).get(k + 1)).toArray(IExpr[]::new);
      } else {
        if (!spec.isList() || spec.argSize() < 2 || spec.argSize() > 3
            || !spec.first().isVariable()) {
          return F.NIL;
        }
        final int from = spec.isList3() ? spec.second().toIntDefault() : 0;
        final int to = ((IAST) spec).last().toIntDefault();
        if (from == Integer.MIN_VALUE || to < from) {
          return F.NIL;
        }
        length = to - from + 1;
        input = k -> u.stream()
            .map(f -> engine.evaluate(F.subst(f, spec.first(), F.ZZ(from + k))))
            .toArray(IExpr[]::new);
      }
      IASTAppendable[] lists = new IASTAppendable[n];
      Arrays.setAll(lists, i -> F.ListAlloc(Math.min(length, 1000)));
      for (int k = 0; k < length; k++) {
        engine.checkTimeLimit();
        for (int i = 0; i < n; i++) {
          lists[i].append(x.e[i][0]);
        }
        if (k < length - 1) {
          Block step = Block.zero(b.cols, 1);
          IExpr[] values = input.apply(k);
          for (int j = 0; j < b.cols; j++) {
            step.e[j][0] = values[j];
          }
          x = a.times(x, engine).plus(b.times(step, engine), engine);
        }
      }
      return F.mapRange(0, n, i -> lists[i]);
    }

    /**
     * The states at the step <code>k</code>. The part of them for which <code>a</code> is a nilpotent
     * matrix depends only on the last inputs.
     */
    private static @AllowNIL IExpr steps(Block a, Block b, Block x0, IAST u, IExpr k,
        EvalEngine engine) throws Failure {
      // the steps are not negative
      IAST inputs = u.map(f -> F.subst(f,
          x -> x.isAST(S.UnitStep, 2) && x.first().equals(k) ? F.C1 : F.NIL));
      if (!ControlDesign.isSingular(a, engine)) {
        Block states = regularSteps(a, b, x0, inputs, k, engine);
        return states == null ? F.NIL : simplified(states, engine);
      }
      Parts parts = Parts.of(Block.identity(a.rows), b, a, engine);
      Block inverse = ControlDesign.inverse(parts.t, "the transformation of the states", engine);
      final int regular = parts.as.rows;
      int[] rows = ControlDesign.all(regular);
      int[] others = ControlDesign.without(a.rows, rows);
      Block states = Block.zero(regular, 1);
      if (regular > 0) {
        states = regularSteps(ControlDesign.inverse(parts.as, "the regular part", engine),
            tidy(engine, inverse.rows(rows), b), tidy(engine, parts.ps, x0), inputs, k, engine);
        if (states == null) {
          return F.NIL;
        }
      }
      Block last = Block.zero(others.length, 1);
      Block power = tidy(engine, inverse.rows(others), b);
      Block free = tidy(engine, inverse.rows(others), x0);
      for (int j = 0; j < others.length; j++) {
        final IExpr step = engine.evaluate(F.Plus(k, F.ZZ(-1 - j)));
        last = last.plus(tidy(engine, power, column(inputs.map(
            f -> engine.evaluate(F.Times(F.UnitStep(step), F.subst(f, k, step)))))), engine);
        final IExpr isStep = F.KroneckerDelta(k, F.ZZ(j));
        last = last.plus(free.map(x -> engine.evaluate(F.Times(x, isStep))), engine);
        power = tidy(engine, parts.n, power);
        free = tidy(engine, parts.n, free);
      }
      return simplified(tidy(engine, parts.t, ControlDesign.column(states, last)), engine);
    }

    private static IExpr simplified(Block column, EvalEngine engine) {
      return column.map(x -> engine.evaluate(F.Simplify(x))).transpose().toList().first();
    }

    /** The states for a regular matrix <code>a</code>, <code>null</code> if a sum isn't known. */
    private static Block regularSteps(Block a, Block b, Block x0, IAST u, IExpr k,
        EvalEngine engine) throws Failure {
      ISymbol i = F.Dummy("i");
      Block power = Block.of(engine.evaluate(F.binaryAST2(S.MatrixPower, a.toList(), k)));
      if (power == null) {
        return null;
      }
      IExpr exponent = F.Plus(k, F.CN1, F.Negate(i));
      Block kernel = tidy(engine, power.map(x -> F.subst(x, k, exponent)), b);
      Block result = tidy(engine, power, x0);
      for (int row = 0; row < a.rows; row++) {
        IASTAppendable sum = F.PlusAlloc(b.cols + 1);
        sum.append(result.e[row][0]);
        for (int j = 0; j < b.cols; j++) {
          IExpr term =
              engine.evaluate(F.Times(kernel.e[row][j], F.subst(u.get(j + 1), k, i)));
          if (!term.isZero()) {
            sum.append(F.Sum(term, F.List(i, F.C0, F.Plus(k, F.CN1))));
          }
        }
        result.e[row][0] = engine.evaluate(sum);
        if (!result.e[row][0].isFree(S.Sum)) {
          return null;
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  private StateSpaceStructure() {}
}
