package org.matheclipse.core.builtin;

import static org.matheclipse.core.expression.F.ArcCos;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.Divide;
import static org.matheclipse.core.expression.F.Dot;
import static org.matheclipse.core.expression.F.List;
import static org.matheclipse.core.expression.F.Norm;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Times;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.apfloat.Apfloat;
import org.hipparchus.complex.Complex;
import org.hipparchus.complex.ComplexField;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalArgumentException;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.exception.MathRuntimeException;
import org.hipparchus.linear.BlockFieldMatrix;
import org.hipparchus.linear.ComplexEigenDecomposition;
import org.hipparchus.linear.DecompositionSolver;
import org.hipparchus.linear.DependentVectorsHandler;
import org.hipparchus.linear.EigenDecompositionNonSymmetric;
import org.hipparchus.linear.EigenDecompositionSymmetric;
import org.hipparchus.linear.FieldDecompositionSolver;
import org.hipparchus.linear.FieldLUDecomposition;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldQRDecomposition;
import org.hipparchus.linear.FieldVector;
import org.hipparchus.linear.HessenbergTransformer;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.OrderedComplexEigenDecomposition;
import org.hipparchus.linear.RealMatrix;
import org.hipparchus.linear.RealVector;
import org.hipparchus.linear.SchurTransformer;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.ToggleFeature;
import org.matheclipse.core.combinatoric.KSubsetsIterable;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.eval.CombinatoricUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.ArgumentTypeStopException;
import org.matheclipse.core.eval.exception.LimitException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractMatrix1Expr;
import org.matheclipse.core.eval.interfaces.AbstractMatrix1Matrix;
import org.matheclipse.core.eval.interfaces.AbstractNonOrderlessArgMultiple;
import org.matheclipse.core.eval.util.FractionFreeElimination;
import org.matheclipse.core.eval.util.SparseExactElimination;
import org.matheclipse.core.eval.util.IndexFunctionDiagonal;
import org.matheclipse.core.eval.util.IndexTableGenerator;
import org.matheclipse.core.eval.util.PivotedLU;
import org.matheclipse.core.eval.util.SymbolicDeterminant;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ASTRealVector;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.ComplexNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.numerics.linalg.ContinuousRiccatiSolver;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiSolver.NoSolutionException;
import org.matheclipse.core.expression.data.FittedModelExpr;
import org.matheclipse.core.expression.data.LinearSolveFunctionExpr;
import org.matheclipse.core.expression.data.NumericArrayExpr;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.INumericArray;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ITensorAccess;
import org.matheclipse.core.numerics.linalg.ApfloatMatrices;
import org.matheclipse.core.numerics.linalg.ComplexSchurForm;
import org.matheclipse.core.numerics.linalg.SparseLinearSolver;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.external.fastutil.ints.IntArrayList;
import org.matheclipse.external.fastutil.ints.IntList;
import org.matheclipse.parser.client.ParserConfig;
import com.google.common.math.LongMath;
import edu.jas.poly.GenPolynomial;
import edu.jas.vector.GenMatrix;

public final class LinearAlgebra {
  /** The options of <code>RowReduce</code> and of the functions built on row reduction. */
  public static final IBuiltInSymbol[] ROW_REDUCE_OPTIONS =
      new IBuiltInSymbol[] {S.Method, S.Modulus, S.Tolerance, S.ZeroTest};

  /** The default values of {@link #ROW_REDUCE_OPTIONS}. */
  public static final IExpr[] ROW_REDUCE_DEFAULTS =
      new IExpr[] {S.Automatic, F.C0, S.Automatic, S.Automatic};

  /**
   * A function which generates a matrix and takes the option <code>TargetStructure</code>:
   * <code>"Dense"</code> gives a list of lists, <code>"Sparse"</code> a sparse array and
   * <code>Automatic</code> the form of {@link #generate(IAST, EvalEngine)}.
   */
  public abstract static class AbstractMatrixGenerator extends AbstractFunctionOptionEvaluator {

    /**
     * Generate the matrix.
     *
     * @param ast the call without its options
     * @param engine the evaluation engine
     * @return {@link F#NIL} if the arguments don't describe a matrix
     */
    protected abstract IExpr generate(IAST ast, EvalEngine engine);

    @Override
    public final IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      final IExpr structure = options[0];
      final boolean sparse = structure.isString("Sparse");
      if (!sparse && !structure.isString("Dense") && structure != S.Automatic) {
        // `1` currently not supported in `2`.
        return Errors.printMessage(ast.topHead(), "unsupported",
            F.list(F.Rule(S.TargetStructure, structure), ast.topHead()), engine);
      }
      IExpr matrix = generate(argSize == ast.argSize() ? ast : ast.copyUntil(argSize + 1), engine);
      if (matrix.isNIL() || structure == S.Automatic || (!sparse && !matrix.isSparseArray())) {
        return matrix;
      }
      if (!sparse) {
        return matrix.normal(false);
      }
      matrix = engine.evaluate(matrix);
      int[] dim = matrix.isMatrix(false);
      if (dim == null || matrix.isSparseArray()) {
        return matrix;
      }
      final IAST rows = (IAST) matrix.normal(false);
      return F.sparseMatrix((i, j) -> rows.getPart(i + 1, j + 1), dim[0], dim[1]);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.TargetStructure, S.Automatic);
    }
  }

  /**
   * <pre>
   * CompanionMatrix({c0, c1, ..., c(n-1)})
   * CompanionMatrix(poly, x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the companion matrix of the monic polynomial with the coefficients
   * <code>c0, c1, ..., c(n-1), 1</code> or of the polynomial <code>poly</code> in <code>x</code>,
   * which is divided by its leading coefficient. A further argument <code>Right</code> (the
   * default), <code>Bottom</code>, <code>Left</code> or <code>Top</code> gives the place of the
   * negated coefficients.
   *
   * </blockquote>
   */
  private static class CompanionMatrix extends AbstractMatrixGenerator {

    /** The coefficients of a polynomial divided by the leading coefficient, which is left out. */
    private static IAST monicCoefficients(IExpr coefficientList, EvalEngine engine) {
      IAST list = (IAST) coefficientList;
      final IExpr leadingCoefficient = list.last();
      return F.mapRange(1, list.argSize(),
          i -> engine.evaluate(F.Divide(list.get(i), leadingCoefficient)));
    }

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr placement = S.Right;
      IAST coefficients;
      if (arg1.isList()) {
        if (ast.argSize() > 2) {
          return F.NIL;
        }
        if (ast.isAST2()) {
          placement = ast.arg2();
        }
        coefficients = (IAST) arg1;
      } else {
        if (ast.isAST1()) {
          return F.NIL;
        }
        if (ast.argSize() == 3) {
          placement = ast.arg3();
        }
        IExpr list = engine.evaluate(F.binaryAST2(S.CoefficientList, arg1, ast.arg2()));
        if (!list.isList() || list.argSize() < 2) {
          // Argument `1` is neither a non-empty list of coefficients nor an explicit polynomial in
          // a given variable.
          return Errors.printMessage(S.CompanionMatrix, "clorpoly", F.list(arg1), engine);
        }
        coefficients = monicCoefficients(list, engine);
      }
      final boolean turned = placement == S.Left || placement == S.Top;
      final boolean transposed = placement == S.Bottom || placement == S.Top;
      if (!turned && !transposed && placement != S.Right) {
        // Specification `1` for placement of coefficients must be Top, Bottom, Left or Right.
        return Errors.printMessage(S.CompanionMatrix, "plspecc", F.list(placement), engine);
      }
      final int n = coefficients.argSize();
      if (n == 0) {
        return F.list(F.CEmptyList);
      }
      return F.matrix((i, j) -> {
        // the position in the matrix with the coefficients in the last column
        int row = turned ? n - 1 - (transposed ? j : i) : (transposed ? j : i);
        int column = turned ? n - 1 - (transposed ? i : j) : (transposed ? i : j);
        if (column == n - 1) {
          return F.Negate(coefficients.get(row + 1));
        }
        return column == row - 1 ? F.C1 : F.C0;
      }, n, n);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * <pre>
   * SavitzkyGolayMatrix(r, k)
   * SavitzkyGolayMatrix({r1, r2, ...}, {k1, k2, ...})
   * SavitzkyGolayMatrix(r, k, d)
   * SavitzkyGolayMatrix({r1, r2, ...}, {k1, k2, ...}, {d1, d2, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the array of the Savitzky-Golay coefficients of the polynomial degree <code>k</code> and
   * the radius <code>r</code>, which is a matrix for a number <code>r</code> and the outer product
   * of the coefficients of each dimension otherwise. The coefficients give the value of the fitted
   * polynomial at the center, or its derivative of order <code>d</code> there.
   *
   * </blockquote>
   */
  private static class SavitzkyGolayMatrix extends AbstractFunctionOptionEvaluator {

    /** The largest radius; the coefficients are computed exactly. */
    private static final int MAX_RADIUS = 1024;

    /**
     * The row <code>d</code> of <code>Inverse(Transpose(a).a).Transpose(a)</code> for the matrix
     * <code>a(i, p) = (i-r)^p</code>, times <code>d!</code>: the derivative of order <code>d</code>
     * of the fitted polynomial at the center.
     */
    private static @AllowNIL IExpr kernel(int radius, int degree, int derivative,
        EvalEngine engine) {
      final int size = 2 * radius + 1;
      final int columns = Math.min(degree, 2 * radius) + 1;
      if (derivative >= columns) {
        // the fitted polynomial has a lower degree
        return F.constantArray(F.C0, size);
      }
      final IInteger[] sums = new IInteger[2 * columns - 1];
      for (int p = 0; p < sums.length; p++) {
        // the sum of k^p for -r <= k <= r
        IInteger sum = F.C0;
        for (int k = -radius; k <= radius; k++) {
          sum = sum.add(power(k, p));
        }
        sums[p] = sum;
      }
      IAST normalMatrix = F.matrix((i, j) -> sums[i + j], columns, columns);
      IExpr solution = engine.evaluate(F.LinearSolve(normalMatrix,
          F.mapRange(0, columns, i -> i == derivative ? F.C1 : F.C0)));
      if (!solution.isList()) {
        return F.NIL;
      }
      final IAST x = (IAST) solution;
      final IExpr factorial = F.Factorial(F.ZZ(derivative));
      return engine.evaluate(F.mapRange(0, size, i -> F.Times(factorial,
          F.mapRange(S.Plus, 0, columns, p -> F.Times(x.get(p + 1), power(i - radius, p))))));
    }

    /** The power <code>base^exponent</code> with the value <code>1</code> for <code>0^0</code>. */
    private static IInteger power(int base, int exponent) {
      return exponent == 0 ? F.C1 : F.ZZ(base).powerRational(exponent);
    }

    /**
     * The values of a list <code>spec</code> or the value of <code>spec</code> for each of the
     * <code>rank</code> dimensions.
     *
     * @return <code>null</code> if the values aren't non-negative machine integers.
     */
    private static int[] dimensions(IExpr spec, int rank) {
      int[] result = new int[rank];
      for (int i = 0; i < rank; i++) {
        IExpr value = spec;
        if (spec.isList()) {
          if (spec.argSize() != rank) {
            return null;
          }
          value = ((IAST) spec).get(i + 1);
        }
        result[i] = value.toIntDefault();
        if (result[i] < 0) {
          return null;
        }
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      IExpr radiusSpec = ast.arg1();
      // a number describes the square matrix
      final int rank = radiusSpec.isList() ? radiusSpec.argSize() : 2;
      int[] radius = dimensions(radiusSpec, rank);
      int[] degree = dimensions(ast.arg2(), rank);
      int[] derivative = argSize >= 3 ? dimensions(ast.arg3(), rank) : new int[rank];
      if (rank == 0 || radius == null || degree == null || derivative == null) {
        return F.NIL;
      }
      IASTAppendable outer = F.ast(S.Outer, rank + 1);
      outer.append(S.Times);
      for (int i = 0; i < rank; i++) {
        if (radius[i] > MAX_RADIUS) {
          ASTElementLimitExceeded.throwIt(2L * radius[i] + 1);
        }
        IExpr kernel = kernel(radius[i], degree[i], derivative[i], engine);
        if (kernel.isNIL()) {
          return F.NIL;
        }
        outer.append(kernel);
      }
      IExpr result = rank == 1 ? outer.arg2() : engine.evaluate(outer);
      IExpr precision = options[0];
      if (precision.isInfinity()) {
        return result;
      }
      return precision == S.MachinePrecision ? engine.evaluate(F.N(result))
          : engine.evaluate(F.N(result, precision));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.WorkingPrecision, S.MachinePrecision);
    }
  }

  public static class Adjugate extends AbstractMatrix1Matrix {

    public static FieldMatrix<IExpr> adjugateMatrix(FieldMatrix<IExpr> matrix,
        Predicate<IExpr> zeroChecker) {
      final EvalEngine engine = EvalEngine.get();
      if (isSymbolicMatrix(matrix)) {
        // division-free cofactor based adjugate; also works for singular matrices
        final FieldMatrix<IExpr> result = cofactorAdjugate(matrix, engine);
        if (result != null) {
          return result;
        }
        // the expansion grew past its budget: fall back to the fraction-free elimination
        return FractionFreeElimination.adjugate(matrix, zeroChecker, engine);
      }
      boolean cofactorsTried = false;
      if (zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest) {
        FieldMatrix<IExpr> inverse = FractionFreeElimination.inverse(matrix);
        if (inverse != null) {
          return inverse.scalarMultiply(FractionFreeElimination.determinant(matrix));
        }
        // the adjugate of a singular matrix is the transposed matrix of its cofactors
        final FieldMatrix<IExpr> result = cofactorAdjugate(matrix, engine);
        if (result != null) {
          return result;
        }
        cofactorsTried = true;
      }
      final PivotedLU<IExpr> solver = PivotedLU.of(matrix, zeroChecker);
      if (!solver.isNonSingular()) {
        // the expansion which grew past its budget isn't repeated
        final FieldMatrix<IExpr> result = cofactorsTried ? null : cofactorAdjugate(matrix, engine);
        if (result != null) {
          return result;
        }
        // Matrix `1` is singular.
        Errors.printMessage(S.Adjugate, "sing", F.list(Convert.matrix2List(matrix, false)), engine);
        return null;
      }
      FieldMatrix<IExpr> inverse = solver.getInverse();
      IExpr det = solver.getDeterminant();
      return inverse.scalarMultiply(det);
    }

    /**
     * The division-free adjugate from the cofactor expansion, which also exists for a singular
     * matrix.
     *
     * @return <code>null</code> if the expansion grows past its budget
     */
    private static FieldMatrix<IExpr> cofactorAdjugate(FieldMatrix<IExpr> matrix,
        EvalEngine engine) {
      final SymbolicDeterminant expansion = SymbolicDeterminant.create(matrix, engine);
      if (expansion == null) {
        return null;
      }
      final IExpr[][] cofactors = expansion.adjugate();
      if (cofactors == null) {
        return null;
      }
      final FieldMatrix<IExpr> result = matrix.copy();
      final int n = matrix.getRowDimension();
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          result.setEntry(i, j, engine.evaluate(F.Expand(cofactors[i][j])));
        }
      }
      return result;
    }

    /**
     * The adjugate of a singular real matrix <code>U.S.Transpose(V)</code> from its singular value
     * decomposition: <code>Det(U)*Det(V)*V.Adjugate(S).Transpose(U)</code>, where the diagonal of
     * <code>Adjugate(S)</code> holds the products of all but one singular value.
     */
    private static RealMatrix singularAdjugate(RealMatrix matrix) {
      final org.hipparchus.linear.SingularValueDecomposition svd =
          new org.hipparchus.linear.SingularValueDecomposition(matrix);
      final double[] sigma = svd.getSingularValues();
      final int n = sigma.length;
      final RealMatrix u = svd.getU();
      final RealMatrix v = svd.getV();
      final double sign = new org.hipparchus.linear.LUDecomposition(u).getDeterminant()
          * new org.hipparchus.linear.LUDecomposition(v).getDeterminant();
      final double[] adjSigma = new double[n];
      for (int i = 0; i < n; i++) {
        double product = sign;
        for (int j = 0; j < n; j++) {
          if (j != i) {
            product *= sigma[j];
          }
        }
        adjSigma[i] = product;
      }
      return v.multiply(org.hipparchus.linear.MatrixUtils.createRealDiagonalMatrix(adjSigma))
          .multiply(u.transpose());
    }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Adjugate, arg1);
    }

    @Override
    public FieldMatrix<IExpr> matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
      return adjugateMatrix(matrix, zeroChecker);
    }

    @Override
    public RealMatrix realMatrixEval(RealMatrix matrix) {
      final org.hipparchus.linear.LUDecomposition lu =
          new org.hipparchus.linear.LUDecomposition(matrix);
      DecompositionSolver solver = lu.getSolver();
      if (!solver.isNonSingular()) {
        return singularAdjugate(matrix);
      }
      RealMatrix inverse = solver.getInverse();
      double det = lu.getDeterminant();
      return inverse.scalarMultiply(det);
    }

    @Override
    public FieldMatrix<Complex> complexMatrixEval(FieldMatrix<Complex> matrix) {
      final PivotedLU<Complex> solver = PivotedLU.of(matrix);

      if (!solver.isNonSingular()) {
        // Matrix `1` is singular.
        Errors.printMessage(S.Adjugate, "sing", F.list(Convert.complexMatrix2List(matrix, false)),
            EvalEngine.get());
        return null;
      }
      FieldMatrix<Complex> inverse = solver.getInverse();
      Complex det = solver.getDeterminant();
      return inverse.scalarMultiply(det);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // necessary for base class AbstractFunctionOptionEvaluator
      setOptions(newSymbol, new IBuiltInSymbol[] {}, new IExpr[] {});
    }
  }

  /**
   *
   *
   * <pre>
   * ArrayDepth(a)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the depth of the non-ragged array <code>a</code>, defined as <code>
   * Length(Dimensions(a))</code>.<br>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ArrayDepth({{a,b},{c,d}})
   * 2
   *
   * &gt;&gt; ArrayDepth(x)
   * 0
   * </pre>
   */
  private static final class ArrayDepth extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = QuantityFunctions.normalizeQuantityArray(ast.arg1());
      return F.ZZ(LinearAlgebraUtil.arrayDepth(arg1));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          F.list(F.Rule(S.AllowedHeads, S.Automatic)));
    }
  }

  private static final class ArrayFlatten extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int rank = 2;
      if (ast.isAST2()) {
        int r = ast.arg2().toMachineInt();
        if (r <= 0) {
          // Non-negative machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.ArrayFlatten, "intnm", ast, 2, engine);
        }
        rank = r;
      }
      if (rank != 2) {
        // Function `1` not implemented
        return Errors.printMessage(S.ArrayFlatten, "zznotimpl", F.List(F.stringx("(rank != 2)")),
            engine);
      }
      boolean sparseArray = false;
      if (arg1.isList() && !arg1.isFree(x -> x.isSparseArray(), false)) {
        final SparseArrayExpr blocks = sparseBlocks((IAST) arg1);
        if (blocks != null) {
          return blocks;
        }
      }
      if (!arg1.isFree(x -> x.isSparseArray(), false)) {
        arg1 = arg1.normal(false);
        sparseArray = true;
      }
      if (arg1.isListOfLists() && arg1.argSize() > 0) {
        IAST list = (IAST) arg1;
        int rowSize = list.argSize();
        int columnSize = list.arg1().argSize();
        if (columnSize <= 0) {
          return F.NIL;
        } else {
          IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
          if (dimensions.size() < rank) {
            // The array depth of the expression at position `1` of `2` must be at least equal
            // to the specified rank `3`.
            return Errors.printMessage(S.ArrayFlatten, "depth", F.List(F.C1, list, F.ZZ(rank)),
                engine);
          }
          int[] rowDimensions = new int[rowSize];
          int[] columnDimensions = new int[columnSize];
          if (resultDimensions(list, rank, rowDimensions, columnDimensions, engine)) {
            try {
              int resultMatrixSize = 1;
              for (int i = 1; i < list.size(); i++) {
                resultMatrixSize += rowDimensions[i - 1];
              }
              IASTAppendable resultMatrix = F.ListAlloc(resultMatrixSize);
              for (int i = 1; i < list.size(); i++) {
                IAST subList = (IAST) list.get(i);
                for (int l = 0; l < rowDimensions[i - 1]; l++) {
                  int resultRowSize = 1;
                  for (int j = 1; j < subList.size(); j++) {
                    resultRowSize += columnDimensions[j - 1];
                  }
                  IASTAppendable resultRow = F.ListAlloc(resultRowSize);
                  for (int j = 1; j < subList.size(); j++) {
                    IExpr element = subList.get(j);
                    boolean isScalar = true;
                    if (element.isList()) {
                      IntArrayList elementDimension = LinearAlgebraUtil.dimensions((IAST) element);
                      if (elementDimension.size() >= rank) {
                        isScalar = false;
                      }
                    }
                    if (isScalar) {
                      for (int k = 0; k < columnDimensions[j - 1]; k++) {
                        resultRow.append(element);
                      }
                    } else {
                      IAST matrix = (IAST) element;
                      for (int k = 0; k < columnDimensions[j - 1]; k++) {
                        resultRow.append(matrix.getPart(l + 1, k + 1));
                      }
                    }

                  }
                  resultMatrix.append(resultRow);
                }
              }
              if (sparseArray) {
                return F.sparseArray(resultMatrix, F.C0);
              }
              return resultMatrix;
            } catch (IndexOutOfBoundsException ioob) {
              // getPart can throw java.lang.IndexOutOfBoundsException:
              return F.NIL;
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /**
     * Flatten a matrix of matrices and scalars without the dense form of the sparse ones.
     *
     * @return <code>null</code> if a block is of another kind or the dimensions don't fit together
     */
    private static SparseArrayExpr sparseBlocks(IAST list) {
      final int rowSize = list.argSize();
      if (rowSize == 0 || !list.arg1().isList() || list.arg1().argSize() == 0) {
        return null;
      }
      final int columnSize = list.arg1().argSize();
      final int[] rows = new int[rowSize];
      final int[] columns = new int[columnSize];
      final IExpr[][] blocks = new IExpr[rowSize][columnSize];
      for (int i = 0; i < rowSize; i++) {
        final IExpr row = list.get(i + 1);
        if (!row.isList() || row.argSize() != columnSize) {
          return null;
        }
        for (int j = 0; j < columnSize; j++) {
          final IExpr block = ((IAST) row).get(j + 1);
          blocks[i][j] = block;
          if (!block.isList() && !block.isSparseArray()) {
            continue;
          }
          final int[] dims = block.isMatrix(false);
          if (dims == null || dims[0] == 0 || dims[1] == 0 //
              || (rows[i] != 0 && rows[i] != dims[0])
              || (columns[j] != 0 && columns[j] != dims[1])) {
            return null;
          }
          rows[i] = dims[0];
          columns[j] = dims[1];
        }
      }
      for (int i = 0; i < rowSize; i++) {
        rows[i] = Math.max(1, rows[i]);
      }
      for (int j = 0; j < columnSize; j++) {
        columns[j] = Math.max(1, columns[j]);
      }
      return SparseArrayExpr.blockMatrix(blocks, rows, columns);
    }

    /**
     * Calculate the results dimensions for every <code>rowDimensions</code> and
     * <code>columnDimensions</code> entry.
     * 
     * @param list
     * @param rank
     * @param rowDimensions <code>1</code> if only scalars are in the i'th row; otherwise the row
     *        dimension, which must be the same for all non-scalars in this row
     * @param columnDimensions <code>1</code> if only scalars are in the i'th column; otherwise the
     *        column dimension, which must be the same for all non-scalars in this column
     * @param engine
     * @return <code>false</code> if the input is not appropriate to be transformed with
     *         <code>ArrayFlatten</code>
     */
    private boolean resultDimensions(IAST list, int rank, int[] rowDimensions,
        int[] columnDimensions, EvalEngine engine) {
      int columnSize = list.arg1().argSize();
      for (int i = 1; i < list.size(); i++) {
        IAST subList = (IAST) list.get(i);
        if (subList.argSize() != columnSize) {
          return false;
        }
        for (int j = 1; j < subList.size(); j++) {
          IExpr element = subList.get(j);
          if (element.isList()) {
            IntArrayList dimensions = LinearAlgebraUtil.dimensions((IAST) element);
            if (dimensions.size() < rank) {
              // a block of a lower depth, like a vector, is a scalar of one row and column
              continue;
            }
            if (rowDimensions[i - 1] != 0 && rowDimensions[i - 1] != dimensions.getInt(0)) {
              Errors.printMessage(S.ArrayFlatten, "match",
                  F.List(F.unaryAST1(S.ArrayFlatten, list), F.ZZ(i), F.C1), engine);
              return false;
            }
            rowDimensions[i - 1] = dimensions.getInt(0);
            if (columnDimensions[j - 1] != 0 && columnDimensions[j - 1] != dimensions.getInt(1)) {
              Errors.printMessage(S.ArrayFlatten, "match",
                  F.List(F.unaryAST1(S.ArrayFlatten, list), F.ZZ(j), F.C2), engine);
              return false;
            }
            columnDimensions[j - 1] = dimensions.getInt(1);
          }
        }
      }
      for (int i = 0; i < rowDimensions.length; i++) {
        if (rowDimensions[i] == 0) {
          rowDimensions[i] = 1;
        }
      }
      for (int i = 0; i < columnDimensions.length; i++) {
        if (columnDimensions[i] == 0) {
          columnDimensions[i] = 1;
        }
      }
      return true;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * CharacteristicPolynomial(matrix, var)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the characteristic polynomial of a <code>matrix</code> for the variable <code>var
   * </code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Characteristic_polynomial">Wikipedia -
   * Characteristic polynomial</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; CharacteristicPolynomial({{1, 2}, {42, 43}}, x)
   * -41-44*x+x^2
   * </pre>
   */
  private static final class CharacteristicPolynomial extends AbstractFunctionEvaluator {

    /**
     * Generate the characteristic polynomial of a <code>n x n</code> square matrix.
     *
     * @param n dimension of the <code>n x n</code> square matrix
     * @param matrix the <code>n x n</code> square matrix
     * @param variable the variable which should be used in the resulting characteristic polynomial
     * @return {@link F#NIL} if the {@link GenMatrix} couldn't be generated
     */

    private static IASTAppendable subtractDiagonalValue(int dimension, IAST matrix, IExpr value) {
      IASTAppendable subtractMatrix = F.ListAlloc(dimension);
      for (int i = 1; i < dimension + 1; i++) {
        IASTMutable row = ((IAST) matrix.get(i)).copy();
        row.set(i, row.get(i).subtract(value));
        subtractMatrix.append(row);
      }
      return subtractMatrix;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] dimensions = ast.arg1().isMatrix();
      if (ast.arg1().isList() && (dimensions == null || dimensions[0] != dimensions[1])) {
        // Argument `1` at position `2` is not a non-empty square matrix.
        return Errors.printPositionMessage(S.CharacteristicPolynomial, "matsq", ast, 1, engine);
      }
      if (dimensions != null && dimensions[0] == dimensions[1]) {
        // a matrix with nXn square dimensions
        int n = dimensions[0];
        IAST matrix = (IAST) ast.arg1().normal(false);
        IExpr variable = ast.arg2();
        if (!variable.isVariable()) {
          // `1` is not a valid variable.
          return Errors.printMessage(S.CharacteristicPolynomial, "ivar", F.list(variable), engine);
        }
        try {
          IExpr det = characteristicPolynomial(n, matrix, variable);
          if (det.isNIL()) {
            det = F.Det(subtractDiagonalValue(n, matrix, variable));
          }
          IExpr polynomial = engine.evaluate(det);
          if (!polynomial.isList()) {
            return polynomial;
          }
        } catch (IllegalArgumentException | UnsupportedOperationException iae) {
          return Errors.printMessage(S.CharacteristicPolynomial, iae, engine);
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  /**
   * Calculates the Cholesky decomposition of a matrix.
   *
   * <p>
   * The Cholesky decomposition of a real symmetric positive-definite matrix A consists of a lower
   * triangular matrix L with same size such that: A = LL<sup>T</sup>. In a sense, this is the
   * square root of A.
   */
  private static final class CholeskyDecomposition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      try {
        IExpr arg1 = ast.arg1();
        int[] dimension = arg1.isMatrix(false);
        if (dimension != null) {
          if (dimension[0] == dimension[1]) {
            if (dimension[0] == 2 || dimension[0] == 3 || arg1.isSparseArray()) {
              arg1 = arg1.normal(false);
            }
            if (arg1.isList() && arg1.isFree(IExpr::isInexactNumber, false)
                && !isSymmetricOrHermitian((IAST) arg1.normal(false))) {
              // The matrix `1` is not hermitian or real and symmetric.
              return Errors.printMessage(ast.topHead(), "herm", F.List(arg1), engine);
            }
            // the closed forms of an exact matrix and a machine matrix are tested up front; a
            // larger exact matrix fails in the numeric decomposition itself
            if (arg1.isList() && arg1.isNumericFunction(true)
                && (dimension[0] <= 3 || !arg1.isFree(IExpr::isInexactNumber, false))
                && !S.PositiveDefiniteMatrixQ.ofQ(engine, arg1)) {
              // The matrix `1` is not positive definite.
              return Errors.printMessage(ast.topHead(), "npdef", F.List(arg1), engine);
            }
            if (arg1.isList()) {
              IAST matrix = (IAST) arg1;
              if (dimension[0] == 2) {
                IExpr a11 = matrix.getPart(1, 1);
                IExpr a12 = matrix.getPart(1, 2);
                IExpr a21 = matrix.getPart(2, 1);
                IExpr a22 = matrix.getPart(2, 2);
                if (a12.equals(a21.conjugate()) || a12.equals(a21)) {
                  // {{Sqrt(a11), a12/Sqrt(a11)}, {0, Sqrt(a22 -
                  // (a12*Conjugate(a12/Sqrt(a11)))/Sqrt(a11))}}
                  IAST choleskyDecomposition = F.List(//
                      F.List(F.Sqrt(a11), //
                          F.Divide(a12, F.Sqrt(a11))), //
                      F.List(F.C0, //
                          F.Sqrt(F.Subtract(a22, F.Times(a12,
                              F.Conjugate(F.Divide(a12, F.Sqrt(a11))), F.Power(a11, F.CN1D2)))))//
                  );
                  choleskyDecomposition.addFlag(Flag.IS_MATRIX);
                  return choleskyDecomposition;
                }
              } else if (dimension[0] == 3) {
                IExpr a11 = matrix.getPart(1, 1);
                IExpr a12 = matrix.getPart(1, 2);
                IExpr a13 = matrix.getPart(1, 3);
                IExpr a21 = matrix.getPart(2, 1);
                IExpr a22 = matrix.getPart(2, 2);
                IExpr a23 = matrix.getPart(2, 3);
                IExpr a31 = matrix.getPart(3, 1);
                IExpr a32 = matrix.getPart(3, 2);
                IExpr a33 = matrix.getPart(3, 3);
                if ((a12.equals(a21.conjugate())//
                    && a13.equals(a31.conjugate())//
                    && a23.equals(a32.conjugate()))
                    || (a12.equals(a21) && a13.equals(a31) && a23.equals(a32))) {
                  IAST choleskyDecomposition =
                      // [$ {{Sqrt(a11), a12/Sqrt(a11), a13/Sqrt(a11)},
                      // {0, Sqrt(a22 - (a12*Conjugate(a12/Sqrt(a11)))/Sqrt(a11)),
                      // (a23 - (a13*Conjugate(a12/Sqrt(a11)))/Sqrt(a11))/
                      // Sqrt(a22 - (a12*Conjugate(a12/Sqrt(a11)))/Sqrt(a11))},
                      // {0, 0, Sqrt(a33 - (a13*Conjugate(a13/Sqrt(a11)))/Sqrt(a11) -
                      // ((a23 - (a13*Conjugate(a12/Sqrt(a11)))/Sqrt(a11))*
                      // (-((a12*Conjugate(a13/Sqrt(a11)))/Sqrt(a11)) + Conjugate(a23))*
                      // Conjugate(1/Sqrt(a22 - (a12*Conjugate(a12/Sqrt(a11)))/Sqrt(a11))))/
                      // Sqrt(a22 - (a12*Conjugate(a12/Sqrt(a11)))/Sqrt(a11)))}} $]
                      F.list(
                          F.list(
                              F.Sqrt(a11), F.Times(F.Power(a11,
                                  F.CN1D2), a12),
                              F.Times(F.Power(a11, F.CN1D2), a13)),
                          F.list(F.C0,
                              F.Sqrt(
                                  F.Plus(a22,
                                      F.Times(F.CN1, F.Power(a11, F.CN1D2), a12,
                                          F.Conjugate(F.Times(F.Power(a11, F.CN1D2), a12))))),
                              F.Times(
                                  // CPD-OFF generated closed-form formula
                                  F.Plus(
                                      a23, F
                                          .Times(F.CN1, F.Power(a11, F.CN1D2), a13,
                                              F.Conjugate(F.Times(F.Power(a11, F.CN1D2), a12)))),
                                  F.Power(
                                      F.Plus(a22,
                                          F.Times(F.CN1, F.Power(a11, F.CN1D2), a12,
                                              F.Conjugate(F.Times(F.Power(a11, F.CN1D2), a12)))),
                                      F.CN1D2))),
                          // CPD-ON
                          F.list(F.C0, F.C0, F.Sqrt(F.Plus(a33,
                              F.Times(F.CN1, F.Power(a11, F.CN1D2), a13,
                                  F.Conjugate(F.Times(F.Power(a11, F.CN1D2), a13))),
                              F.Times(
                                  // CPD-OFF generated closed-form formula
                                  F.CN1, F
                                      .Plus(a23,
                                          F.Times(F.CN1, F.Power(a11, F.CN1D2), a13,
                                              F.Conjugate(F.Times(F.Power(a11, F.CN1D2), a12)))),
                                  F.Power(
                                      F.Plus(a22,
                                          F.Times(F.CN1, F.Power(a11, F.CN1D2), a12, F.Conjugate(
                                              // CPD-ON
                                              F.Times(F.Power(a11, F.CN1D2), a12)))),
                                      F.CN1D2),
                                  F.Plus(F.Times(F.CN1, F.Power(a11, F.CN1D2), a12, F
                                      .Conjugate(F.Times(F.Power(a11, F.CN1D2), a13))), F
                                          .Conjugate(a23)),
                                  F.Conjugate(
                                      F.Power(
                                          F.Plus(a22,
                                              F.Times(F.CN1, F.Power(a11, F.CN1D2), a12,
                                                  F.Conjugate(
                                                      F.Times(F.Power(a11, F.CN1D2), a12)))),
                                          F.CN1D2))))))); // $$;
                  choleskyDecomposition.addFlag(Flag.IS_MATRIX);
                  return choleskyDecomposition;
                }
              }
            }
            if (arg1.isList() && dimension[0] <= MAX_EXACT_CHOLESKY
                && arg1.isFree(IExpr::isInexactNumber, false) && arg1.isNumericFunction(true)) {
              return recursiveCholesky((IAST) arg1, dimension[0], true, ast, engine);
            }
            if (arg1.isList() && arg1.isNumericFunction(true)
                && (!arg1.isFree(IExpr::isArbitraryPrecisionNumber, false)
                    || !arg1.isFree(IExpr::isComplexNumeric, false))
                && S.HermitianMatrixQ.ofQ(engine, arg1)) {
              // the decomposition below knows real machine numbers only
              return recursiveCholesky((IAST) arg1, dimension[0], false, ast, engine);
            }
            RealMatrix matrix = arg1.toRealMatrix();
            if (matrix != null) {
              final org.hipparchus.linear.CholeskyDecomposition dcomposition =
                  new org.hipparchus.linear.CholeskyDecomposition(matrix);
              // Returns the transpose of the matrix L of the decomposition.
              return new ASTRealMatrix(dcomposition.getLT(), false);
            }
          }
          // The matrix `1` is not hermitian or real and symmetric.
          return Errors.printMessage(ast.topHead(), "herm", F.List(arg1), engine);
        }
      } catch (final ValidateException ve) {
        return Errors.printMessage(ast.topHead(), ve, engine);
      } catch (final MathRuntimeException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
        // org.hipparchus.exception.MathIllegalArgumentException: inconsistent dimensions: 0 != 3
      } catch (final IndexOutOfBoundsException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      }
      return F.NIL;
    }

    /** The largest exact matrix which is decomposed exactly. */
    private static final int MAX_EXACT_CHOLESKY = 8;

    /**
     * The upper triangular <code>U</code> with <code>ConjugateTranspose(U).U == matrix</code> of an
     * Hermitian matrix, computed row by row:
     * <code>U[i,i] = Sqrt(a[i,i] - Sum(|U[k,i]|^2, k&lt;i))</code> and
     * <code>U[i,j] = (a[i,j] - Sum(Conjugate(U[k,i]) U[k,j], k&lt;i))/U[i,i]</code>.
     *
     * @param exact <code>false</code> for a matrix with inexact numbers
     * @return the decomposition, or the message <code>npdef</code> if a pivot is not positive
     */
    private static IExpr recursiveCholesky(IAST matrix, int n, boolean exact, IAST ast,
        EvalEngine engine) {
      IExpr[][] u = new IExpr[n][n];
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        IASTAppendable pivot = F.PlusAlloc(i + 1);
        pivot.append(matrix.getPart(i + 1, i + 1));
        for (int k = 0; k < i; k++) {
          pivot.append(F.Times(F.CN1, u[k][i], F.Conjugate(u[k][i])));
        }
        // the diagonal is real, except for the rounding of inexact numbers
        IExpr square = engine.evaluate(exact ? F.Together(pivot) : F.Re(pivot));
        if (!square.isPositiveResult()) {
          // The matrix `1` is not positive definite.
          return Errors.printMessage(ast.topHead(), "npdef", F.List(matrix), engine);
        }
        u[i][i] = engine.evaluate(F.Sqrt(square));
        for (int j = i + 1; j < n; j++) {
          IASTAppendable sum = F.PlusAlloc(i + 1);
          sum.append(matrix.getPart(i + 1, j + 1));
          for (int k = 0; k < i; k++) {
            sum.append(F.Times(F.CN1, F.Conjugate(u[k][i]), u[k][j]));
          }
          final IExpr quotient = F.Divide(sum, u[i][i]);
          u[i][j] = engine.evaluate(exact ? F.Together(quotient) : quotient);
        }
        for (int j = 0; j < i; j++) {
          u[i][j] = F.C0;
        }
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        result.append(F.List(u[i]));
      }
      result.addFlag(Flag.IS_MATRIX);
      return result;
    }

    /**
     * A matrix whose entries are symmetric as expressions and have no non-real numeric entry, or
     * Hermitian with a diagonal that equals its conjugate. <code>{{p,q},{Conjugate(q),r}}</code> is
     * neither for a symbolic <code>p</code>, nor is <code>{{2,I},{I,2}}</code>.
     */
    private static boolean isSymmetricOrHermitian(IAST matrix) {
      final int n = matrix.argSize();
      boolean symmetric = true;
      boolean hermitian = true;
      for (int i = 1; i <= n; i++) {
        IExpr diagonal = matrix.getPart(i, i);
        if (!diagonal.equals(diagonal.conjugate())) {
          hermitian = false;
        }
        if (isNonRealNumeric(diagonal)) {
          symmetric = false;
        }
        for (int j = i + 1; j <= n; j++) {
          IExpr upper = matrix.getPart(i, j);
          IExpr lower = matrix.getPart(j, i);
          if (!upper.equals(lower) || isNonRealNumeric(upper)) {
            symmetric = false;
          }
          if (!upper.equals(lower.conjugate())) {
            hermitian = false;
          }
        }
      }
      return symmetric || hermitian;
    }

    /** A numeric entry which isn't real; a symbolic entry may stand for a real number. */
    private static boolean isNonRealNumeric(IExpr entry) {
      return entry.isNumericFunction(true) && !entry.isRealResult();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  public static class Cofactor extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      int[] dims = arg1.isMatrix();
      if (dims != null && arg2.isList2()) {
        if (dims[0] == 0 || dims[1] == 0) {
          // TODO error message
          return F.NIL;
        }
        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }
        IAST matrix = (IAST) arg1;
        int i = arg2.first().toMachineInt();
        int j = arg2.second().toMachineInt();
        if (i <= 0 || j <= 0) {
          // TODO error message
          return F.NIL;
        }
        if (i > dims[0] || j > dims[1]) {
          // TODO error message
          return F.NIL;
        }
        if (i + j < 0) {
          // TODO overflow error message
          return F.NIL;
        }
        // (-1)^(i + j)*Det(Drop(matrix, {i}, {j}))
        return F.Times(F.Power(-1, F.ZZ(i + j)), //
            F.Det( //
                F.Drop(matrix, F.list(F.ZZ(i)), F.list(F.ZZ(j))) //
            ));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }
  /**
   *
   *
   * <pre>
   * ConjugateTranspose(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the transposed <code>matrix</code> with conjugated matrix elements.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Transpose">Wikipedia - Transpose</a>
   * <li><a href="http://en.wikipedia.org/wiki/Complex_conjugation">Wikipedia - Complex
   * conjugation</a>
   * </ul>
   */
  private static final class ConjugateTranspose extends Transpose {

    /** {@inheritDoc} */
    @Override
    protected IExpr transform(final IExpr expr) {
      return expr.conjugate();
    }

    /** {@inheritDoc} */
    @Override
    protected boolean isConjugate() {
      return true;
    }
  }

  /**
   *
   *
   * <pre>
   * Cross(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the vector cross product of <code>a</code> and <code>b</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Cross_product">Wikipedia: Cross product</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Cross({x1, y1, z1}, {x2, y2, z2})
   * {-y2*z1+y1*z2,x2*z1-x1*z2,-x2*y1+x1*y2}
   *
   * &gt;&gt; Cross({x, y})
   * {-y,x}
   * </pre>
   *
   * <p>
   * The arguments are expected to be vectors of equal length, and the number of arguments is
   * expected to be 1 less than their length.
   *
   * <pre>
   * &gt;&gt; Cross({1, 2}, {3, 4, 5})
   * Cross({1, 2}, {3, 4, 5})
   * </pre>
   */
  public static final class Cross extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final int dim1 = arg1.isVector();
      if (dim1 < 0) {
        // not a vector; maybe the arguments evaluate to vectors later on
        return F.NIL;
      }
      // `n-1` vectors of length `n` define exactly one orthogonal direction
      boolean equalLength = true;
      for (int i = 2; i < ast.size(); i++) {
        if (ast.get(i).isVector() != dim1) {
          equalLength = false;
          break;
        }
      }
      if (!equalLength || ast.argSize() != dim1 - 1) {
        // The arguments are expected to be vectors of equal length, and the number of arguments is
        // expected to be 1 less than their length.
        return Errors.printMessage(ast.topHead(), "nonn1", F.CEmptyList, engine);
      }
      if (ast.isAST1()) {
        // Cross({a,b}) -> {-b,a}
        final IAST v1 = (IAST) arg1.normal(false);
        if (v1.isAST2()) {
          return List(F.Negate(v1.arg2()), v1.arg1());
        }
      } else if (ast.isAST2()) {
        final IAST v1 = (IAST) arg1.normal(false);
        final IAST v2 = (IAST) ast.arg2().normal(false);
        if (v1.isAST3() && v2.isAST3()) {
          return List(Plus(F.Times(v1.arg2(), v2.arg3()), Times(F.CN1, v1.arg3(), v2.arg2())),
              Plus(F.Times(v1.arg3(), v2.arg1()), Times(F.CN1, v1.arg1(), v2.arg3())),
              Plus(F.Times(v1.arg1(), v2.arg2()), Times(F.CN1, v1.arg2(), v2.arg1())));
        }
      }
      return generalizedCross(ast, dim1);
    }

    /**
     * The vector orthogonal to <code>n-1</code> vectors of length <code>n</code>: the expansion of
     * the determinant whose last row are the unit vectors, so that
     * <code>Cross({1,0,0,0},{0,1,0,0},{0,0,1,0})</code> is <code>{0,0,0,1}</code>.
     */
    private static IExpr generalizedCross(IAST ast, int n) {
      IAST rows = ast.map(S.List, x -> x.normal(false));
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        final int column = i;
        IExpr minor = F.Det(rows.map(row -> ((IAST) row).removeAtCopy(column)));
        result.append((n + i) % 2 == 0 ? minor : F.Negate(minor));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }
  }

  private static class DesignMatrix extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr m = ast.arg1();
      if (m.isVector() > 0 && ast.arg3().isSymbol()) {
        // the values y1, y2, ... are the points {1, y1}, {2, y2}, ...
        IAST vector = (IAST) m.normal(false);
        IExpr points = F.mapRange(1, vector.size(), i -> F.list(F.ZZ(i), vector.get(i)));
        IExpr designMatrix = engine.evaluate(ast.setAtCopy(1, points));
        if (designMatrix.isList() && vector.exists(x -> x.isInexactNumber())) {
          return engine.evalN(designMatrix);
        }
        return designMatrix;
      }
      int[] dim = m.isMatrix(false);
      if (dim != null && dim[1] >= 2) {
        // double[][] matrix = m.toDoubleMatrix(false);
        IAST basisFunctions = ast.arg2().makeList();
        IAST variables = ast.arg3().makeList();
        if (dim[1] - 1 != variables.argSize()) {
          // The number of coordinates (`1`) is not equal to the number of variables (`2`).
          return Errors.printMessage(S.DesignMatrix, "fitc",
              F.List(F.ZZ(dim[1] - 1), F.ZZ(variables.argSize())), engine);
        }
        // Intercept will be controlled by the 'basisFunctions'-list (i.e. if '1' is included).
        if (!basisFunctions.exists(f -> f.isOne())) {
          IASTAppendable temp = F.ListAlloc(basisFunctions.size());
          temp.append(F.C1);
          temp.appendArgs(basisFunctions);
          basisFunctions = temp;
        }

        IAST designMatrix =
            FittedModelExpr.designMatrixSymbolic(m, basisFunctions, variables, engine);
        return designMatrix;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * Det(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the determinant of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Determinant">Wikipedia: Determinant</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Det({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})
   * -2
   * </pre>
   *
   * <p>
   * Symbolic determinant:
   *
   * <pre>
   * &gt;&gt; Det({{a, b, c}, {d, e, f}, {g, h, i}})
   * -c*e*g+b*f*g+c*d*h-a*f*h-b*d*i+a*e*i
   * </pre>
   */
  public static class Det extends AbstractMatrix1Expr {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        return SymbolicArrayFunctions.detSymbolic(arg1, engine);
      }
      IInteger modulus = ruleModulus(ast, engine);
      if (modulus != null) {
        // the determinant of the integer matrix reduced modulo n is the determinant modulo n, so
        // this also works for a composite modulus
        IExpr determinant = engine.evaluate(F.Det(arg1));
        if (determinant.isRational()) {
          IInteger value = modularValue(determinant, modulus);
          return value != null ? value : modularFailed(S.Det, arg1, modulus, engine);
        }
        return F.NIL;
      }
      if (arg1 instanceof SparseArrayExpr && ast.isAST1()) {
        final IExpr determinant =
            SparseExactElimination.determinant((SparseArrayExpr) arg1, engine);
        if (determinant != null) {
          return determinant;
        }
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Det, arg1);
    }

    @Override
    public IExpr matrixEval(final FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker,
        IAST ast) {
      return determinant(matrix, zeroChecker);
    }

    @Override
    public IExpr realMatrixEval(RealMatrix matrix, EvalEngine engine, IAST ast) {
      // the threshold of the decomposition is absolute; for the scaled columns it is relative
      final int[] exponents = columnExponents(matrix);
      final org.hipparchus.linear.LUDecomposition lu =
          new org.hipparchus.linear.LUDecomposition(scaleColumns(matrix, exponents));
      if (!lu.getSolver().isNonSingular()) {
        return F.CD0;
      }
      // the product of the pivots may leave the range of the machine numbers in between
      long exponent = 0;
      for (int e : exponents) {
        exponent += e;
      }
      double product = SparseExactElimination.isOddPermutation(lu.getPivot()) ? -1.0 : 1.0;
      final RealMatrix u = lu.getU();
      for (int i = 0; i < exponents.length; i++) {
        product *= u.getEntry(i, i);
        final int e = Math.getExponent(product);
        product = Math.scalb(product, -e);
        exponent += e;
      }
      final double determinant =
          Math.scalb(product, (int) Math.max(-5000L, Math.min(5000L, exponent)));
      if (Double.isFinite(determinant) && (determinant != 0.0 || product == 0.0)) {
        return F.num(determinant);
      }
      return F.Times(F.num(product), F.Power(F.num(2.0), F.ZZ(exponent)));
    }
  }

  private static class Diagonal extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList() || arg1.isSparseArray()) {
        final int diff;
        if (ast.size() > 2) {
          diff = ast.arg2().toMachineInt();
          if (F.isNotPresent(diff)) {
            return F.NIL;
          }
        } else {
          diff = 0;
        }
        if (arg1.isList()) {
          final IAST rows = (IAST) arg1;
          final IASTAppendable diagonal = F.ListAlloc(rows.argSize());
          // the diagonal ends at the first row without an element on it
          for (long i = Math.max(1L, 1L - diff); i < rows.size(); i++) {
            final IExpr row = rows.get((int) i);
            if (!row.isList() || i + diff > row.argSize()) {
              break;
            }
            diagonal.append(((IAST) row).get((int) (i + diff)));
          }
          return diagonal;
        } else if (arg1.isSparseArray()) {
          final SparseArrayExpr sparseArray = (SparseArrayExpr) arg1;
          return sparseArray.getDimension().length == 1 ? F.CEmptyList : sparseArray.diagonal(diff);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * DiagonalMatrix(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives a matrix with the values in $list$ on its diagonal and zeroes elsewhere.
   *
   * </blockquote>
   *
   * <pre>
   * DiagonalMatrix(list, k)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives a matrix with the values in $list$ on the $k$-th diagonal and zeroes elsewhere.
   *
   * </blockquote>
   *
   * <pre>
   * DiagonalMatrix(list, k, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * pads with zeroes to create an $n$ x $n$ matrix.
   *
   * </blockquote>
   *
   * <pre>
   * &gt;&gt; DiagonalMatrix({1, 2, 3})
   * {{1, 0, 0}, {0, 2, 0}, {0, 0, 3}}
   *
   * &gt;&gt; MatrixForm(%)
   *  1   0   0
   *  0   2   0
   *  0   0   3
   *
   * &gt;&gt; DiagonalMatrix({a, b}, 1)
   * {{0, a, 0}, {0, 0, b}, {0, 0, 0}}
   *
   * &gt;&gt; DiagonalMatrix({1, 2, 3}, 0, 4)
   * {{1, 0, 0, 0}, {0, 2, 0, 0}, {0, 0, 3, 0}, {0, 0, 0, 0}}
   *
   * &gt;&gt; DiagonalMatrix(a + b)
   * DiagonalMatrix(a + b)
   * </pre>
   */
  private static class DiagonalMatrix extends AbstractMatrixGenerator {

    /**
     * Determine the dimensions of the result matrix.
     *
     * @param ast the <code>DiagonalMatrix(list, k, n)</code> or
     *        <code>DiagonalMatrix(list, k, {rows, columns})</code> expression
     * @param length the number of elements of the diagonal
     * @param offset the <code>k</code>-th diagonal on which the elements are placed
     * @return the number of rows and columns of the result matrix
     */
    private static int[] matrixSize(final IAST ast, int length, int offset) {
      if (ast.size() > 3 && ast.arg3().isList2()) {
        // {rows, columns}
        final int rows = Validate.checkIntType((IAST) ast.arg3(), 1, 0);
        final int columns = Validate.checkIntType((IAST) ast.arg3(), 2, 0);
        if ((long) rows * columns > Config.MAX_AST_SIZE) {
          ASTElementLimitExceeded.throwIt((long) rows * columns);
        }
        return new int[] {rows, columns};
      }
      final long size =
          ast.size() > 3 ? Validate.checkIntType(ast, 3, 0) : length + Math.abs((long) offset);
      if (size > Config.MAX_MATRIX_DIMENSION_SIZE) {
        ASTElementLimitExceeded.throwIt(size * size);
      }
      return new int[] {(int) size, (int) size};
    }

    /**
     * Determine the element of the diagonal which is placed at the position <code>(i, j)</code> of
     * the result matrix.
     *
     * @param i the row index of the result matrix (Java convention starting with <code>0</code>)
     * @param j the column index of the result matrix (Java convention starting with <code>0</code>)
     * @param offset the <code>k</code>-th diagonal on which the elements are placed
     * @param length the number of elements of the diagonal
     * @return the index of the diagonal element (convention starting with <code>1</code>) or
     *         <code>-1</code> if the position isn't on the <code>k</code>-th diagonal
     */
    private static int diagonalIndex(int i, int j, int offset, int length) {
      if ((long) j - i != offset) {
        return -1;
      }
      // on the k-th diagonal the row index is used for k >= 0 and the column index for k < 0
      final int index = Math.min(i, j);
      return index < length ? index + 1 : -1;
    }

    @Override
    protected @AllowNIL IExpr generate(IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final int offset = ast.size() > 2 ? Validate.checkIntType(ast, 2, Config.INVALID_INT) : 0;
      int dimension = arg1.isVector();
      final IAST vector;
      if (dimension >= 0) {
        if (arg1.isSparseArray()) {
          // for sparse array vector input return a sparse array diagonal matrix
          ISparseArray sparseArray = (ISparseArray) arg1;
          final int length = sparseArray.getDimension()[0];
          int[] size = matrixSize(ast, length, offset);
          return SparseArrayExpr.diagonalMatrix(i -> sparseArray.getIndex(i), length, offset,
              size[0], size[1]);
        }
        IExpr normal = arg1.normal(false);
        if (normal.isAST()) {
          vector = (IAST) normal;
        } else {
          vector = F.NIL;
        }
      } else if (arg1.isList() && ((IAST) arg1).argSize() > 0
          && ((IAST) arg1).forAll(x -> x.isList())) {
        // A structured diagonal matrix could not be constructed from `1`.
        return Errors.printMessage(S.DiagonalMatrix, "nosmat", F.List(arg1), engine);
      } else if (arg1.isList() && ((IAST) arg1).exists(x -> x.isList())) {
        // Argument `1` at position `2` is not a non-empty vector.
        return Errors.printMessage(S.DiagonalMatrix, "vector", F.List(arg1, F.C1), engine);
      } else if (arg1.isList()) {
        vector = (IAST) arg1;
      } else {
        vector = F.NIL;
      }
      if (vector.isPresent()) {
        final int length = vector.argSize();
        int[] size = matrixSize(ast, length, offset);
        // a diagonal with an inexact number is padded with inexact zeroes
        final IExpr zero = vector.exists(x -> x.isInexactNumber()) ? F.CD0 : F.C0;
        return F.matrix((i, j) -> {
          int index = diagonalIndex(i, j, offset, length);
          return index < 0 ? zero : vector.get(index);
        }, size[0], size[1]);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   *
   *
   * <pre>
   * Dimensions(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of the dimensions of the expression <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * A vector of length 3:
   *
   * <pre>
   * &gt;&gt; Dimensions({a, b, c})
   *  = {3}
   * </pre>
   *
   * <p>
   * A 3x2 matrix:
   *
   * <pre>
   * &gt;&gt; Dimensions({{a, b}, {c, d}, {e, f}})
   *  = {3, 2}
   * </pre>
   *
   * <p>
   * Ragged arrays are not taken into account:
   *
   * <pre>
   * &gt;&gt; Dimensions({{a, b}, {b, c}, {c, d, e}})
   * {3}
   * </pre>
   *
   * <p>
   * The expression can have any head:
   *
   * <pre>
   * &gt;&gt; Dimensions[f[f[a, b, c]]]
   * {1, 3}
   * &gt;&gt; Dimensions({})
   * {0}
   * &gt;&gt; Dimensions({{}})
   * {1, 0}
   * </pre>
   */
  private static class Dimensions extends AbstractFunctionEvaluator {

    private static IAST getDimensions(final IAST ast, int maximumLevel) {
      // a QuantityArray measures as the array it stands for, not as its two arguments
      IAST list = (IAST) QuantityFunctions.normalizeQuantityArray(ast.arg1());
      IExpr header = list.head();
      final IntList dims = LinearAlgebraUtil.dimensions(list, header, maximumLevel - 1);
      return F.mapRange(0, dims.size(), i -> F.ZZ(dims.getInt(i)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int maximumLevel = Integer.MAX_VALUE;
      if (ast.isAST2()) {
        maximumLevel = ast.arg2().toMachineInt();
        if (maximumLevel < 0) {
          if (ast.arg2().isNumber()) {
            // Positive integer (less equal 2147483647) expected at position `2` in `1`.
            return Errors.printPositionMessage(S.Dimensions, "intpm", ast, 2, engine);
          }
          return F.NIL;
        }
      }
      IExpr arg1 = ast.arg1();
      IAST tabular = TabularFunctions.dimensions(arg1);
      if (tabular.isPresent()) {
        // rows and columns of a table
        return maximumLevel >= 2 ? tabular : maximumLevel == 1 ? F.list(tabular.arg1()) : F.CEmptyList;
      }
      // isASTOrAssociation, not isAST: ASTAssociation deliberately reports isAST() == false, so
      // an association fell straight through to the empty list and Dimensions(<|a -> {1, 2}|>)
      // answered {} instead of {1}.
      if (arg1.isASTOrAssociation()) {
        if (maximumLevel > 0) {
          return getDimensions(ast, maximumLevel);
        }
      } else if (arg1.isSparseArray()) {
        if (maximumLevel > 0) {
          return getDimensions(((ISparseArray) arg1).getDimension(), maximumLevel);
        }
      } else if (arg1.isNumericArray()) {
        if (maximumLevel > 0) {
          return getDimensions(((INumericArray) arg1).getDimension(), maximumLevel);
        }
      }

      return F.CEmptyList;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    private IExpr getDimensions(int[] dims, int maximumLevel) {
      if (dims.length > maximumLevel) {
        int[] dest = new int[maximumLevel];
        System.arraycopy(dims, 0, dest, 0, maximumLevel);
        return F.ast(S.List, dest);
      }
      return F.ast(S.List, dims);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          F.list(F.Rule(S.AllowedHeads, S.Automatic)));
    }
  }

  /**
   *
   *
   * <pre>
   * Dot(x, y) or x . y
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * <code>x . y</code> computes the vector dot product or matrix product <code>x . y</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Matrix_multiplication">Wikipedia - Matrix
   * multiplication</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <p>
   * Scalar product of vectors:
   *
   * <pre>
   * &gt;&gt; {a, b, c} . {x, y, z}
   * a*x+b*y+c*z
   * </pre>
   *
   * <p>
   * Product of matrices and vectors:
   *
   * <pre>
   * &gt;&gt; {{a, b}, {c, d}} . {x, y}
   * {a*x+b*y,c*x+d*y}
   * </pre>
   *
   * <p>
   * Matrix product:
   *
   * <pre>
   * &gt;&gt; {{a, b}, {c, d}} . {{r, s}, {t, u}}
   * {{a*r+b*t,a*s+b*u}, {c*r+d*t,c*s+d*u}}
   *
   * &gt;&gt; a . b
   * a.b
   * </pre>
   */
  public static class Dot extends AbstractNonOrderlessArgMultiple {

    @Override
    public @AllowNIL IExpr e2ObjArg(IAST ast, final IExpr arg1, final IExpr arg2) {
      if (SymbolicArrayUtil.isArrayValued(arg1) || SymbolicArrayUtil.isArrayValued(arg2)) {
        // a symbolic array has size() == 1 like every other atom, so it would be swallowed by the
        // empty-argument test below
        IExpr symbolicResult = SymbolicArrayFunctions.dotSymbolic(arg1, arg2, EvalEngine.get());
        if (symbolicResult.isPresent()) {
          return symbolicResult;
        }
        return F.NIL;
      }

      if (arg1.size() == 1 && arg2.size() == 1) {
        if (arg1.isList() && arg2.isList()) {
          return F.C0;
        }
        return F.NIL;
      }
      if (!((arg1.isList() || arg1.isSparseArray()) && (arg2.isList() || arg2.isSparseArray()))
          && !(arg1.isAST(S.TransformationFunction, 2)
              && arg2.isAST(S.TransformationFunction, 2))) {
        // a noncommutative product such as a.b of non-lists stays as it is
        return F.NIL;
      }

      // the entries are sums of products: {{a+b,c}}.{{d},{x}} is {{(a+b)*d+c*x}}, while an algorithm
      // which needs one fraction per entry calls LinearAlgebraUtil#dotTogether
      final EvalEngine engine = EvalEngine.get();
      try {
        if (arg1.isAST(S.TransformationFunction, 2) && arg2.isAST(S.TransformationFunction, 2)) {
          // Dot(TransformationFunction(a_), TransformationFunction(b_)) := TransformationFunction(
          // a.b )
          IExpr a = arg1.first();
          IExpr b = arg2.first();
          return F.TransformationFunction(F.Dot(a, b));
        }
        IExpr temp = numericalDot(arg1, arg2);
        if (temp.isPresent()) {
          if (Convert.isFiniteResult(temp)) {
            return temp;
          }
          // the doubles overflowed: the evaluator's Times and Plus carry the products over to
          // arbitrary precision
          IExpr inner = S.Inner.ofNIL(engine, S.Times, arg1, arg2, S.Plus);
          if (inner.isPresent()) {
            return inner;
          }
          // Inner of a sparse array stays unevaluated: the general path below
        }

        final IntList dimensions1 =
            LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, true);
        final int dims1Size = dimensions1.size();
        if (dims1Size == 0) {
          return F.NIL;
        }
        final IntList dimensions2 =
            LinearAlgebraUtil.dimensions(arg2, S.List, Integer.MAX_VALUE, true);
        final int dims2Size = dimensions2.size();
        if (dims2Size == 0) {
          return F.NIL;
        }
        if (dimensions1.getInt(dims1Size - 1) != dimensions2.getInt(0)) {
          // Tensors `1` and `2` have incompatible shapes.
          return Errors.printMessage(ast.topHead(), "dotsh", F.list(arg1, arg2), engine);
        }

        if (dims1Size == 2) {
          FieldMatrix<IExpr> matrix0;
          matrix0 = Convert.list2Matrix(arg1);
          if (matrix0 != null) {
            if (dims2Size == 2) {
              FieldMatrix<IExpr> matrix1 = Convert.list2Matrix(arg2);
              if (matrix1 instanceof SparseArrayExpr.SparseExprMatrix
                  && !(matrix0 instanceof SparseArrayExpr.SparseExprMatrix)) {
                return Convert.matrix2Expr(
                    ((SparseArrayExpr.SparseExprMatrix) matrix1).preMultiply(matrix0));
              }
              if (matrix1 != null) {
                return sparseIfBoth(Convert.matrix2Expr(matrix0.multiply(matrix1)), arg1, arg2);
              }
            } else if (dims2Size == 1) {
              FieldVector<IExpr> vector1 = Convert.list2Vector(arg2);
              if (vector1 != null) {
                return sparseIfBoth(Convert.vector2Expr(matrix0.operate(vector1)), arg1, arg2);
              }
            }
          }
        } else {
          if (dims1Size == 1) {
            int dim = dimensions1.getInt(0);
            if (dim == 0) {
              if (arg2.isVector() == 0) {
                return F.C0;
              }
            } else {
              FieldVector<IExpr> vector0 = Convert.list2Vector(arg1);
              if (vector0 != null) {
                if (dims2Size == 2) {
                  FieldMatrix<IExpr> matrix1 = Convert.list2Matrix(arg2);
                  if (matrix1 != null) {
                    return sparseIfBoth(Convert.vector2Expr(matrix1.preMultiply(vector0)), arg1,
                        arg2);
                  }
                } else if (dims2Size == 1) {
                  FieldVector<IExpr> vector1 = Convert.list2Vector(arg2);
                  if (vector1 != null) {
                    return vector0.dotProduct(vector1);
                  }
                }
              }
            }
          }
        }

        if ((dims1Size > 2 || dims2Size > 2)
            && (arg1.isSparseArray() || arg2.isSparseArray())) {
          final IExpr product = sparseTensorDot(arg1, arg2, engine);
          if (product.isPresent()) {
            return product;
          }
        }
        return S.Inner.ofNIL(EvalEngine.get(), S.Times, arg1, arg2, S.Plus);
      } catch (IllegalArgumentException iae) {
        // print message: Nonrectangular tensor encountered
        return Errors.printMessage(ast.topHead(), "rect", F.list(ast), engine);
      } catch (final RuntimeException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      }
    }

    /**
     * The product with a sparse array of rank 3 or more, from the stored elements. It is a sparse
     * array, also if one of the factors is a list.
     *
     * @return {@link F#NIL} if a factor isn't a full array with the default value 0
     */
    private static @AllowNIL IExpr sparseTensorDot(IExpr arg1, IExpr arg2, EvalEngine engine) {
      final IExpr a = arg1.isList() ? SparseArrayExpr.newDenseList((IAST) arg1, F.C0) : arg1;
      final IExpr b = arg2.isList() ? SparseArrayExpr.newDenseList((IAST) arg2, F.C0) : arg2;
      if (a instanceof SparseArrayExpr && b instanceof SparseArrayExpr) {
        final SparseArrayExpr product =
            SparseArrayExpr.dot((SparseArrayExpr) a, (SparseArrayExpr) b, engine);
        if (product != null) {
          return product;
        }
      }
      return F.NIL;
    }

    /**
     * The product of vectors and matrices is a sparse array only if both factors are sparse arrays,
     * otherwise a list.
     */
    private static IExpr sparseIfBoth(IExpr product, IExpr arg1, IExpr arg2) {
      if (!product.isSparseArray() || (arg1.isSparseArray() && arg2.isSparseArray())) {
        return product;
      }
      final IExpr list = product.normal(false);
      // sets the flag for the output as a matrix
      list.isMatrix(true);
      return list;
    }

    @Override
    public IExpr evaluateAST1(final IAST ast, EvalEngine engine) {
      return ast.arg1();
    }

    private @AllowNIL IExpr numericalDot(final IExpr o0, final IExpr o1) throws MathIllegalArgumentException {
      if (o0.isRealMatrix()) {
        if (o1.isMatrix() != null) {
          RealMatrix m1 = o1.toRealMatrix();
          if (m1 != null) {
            RealMatrix m0 = o0.toRealMatrix();
            return new ASTRealMatrix(m0.multiply(m1), false);
          }
        } else if (o1.isVector() != (-1)) {
          RealVector m1 = o1.toRealVector();
          if (m1 != null) {
            RealMatrix m0 = o0.toRealMatrix();
            return new ASTRealVector(m0.operate(m1), false);
          }
        }
      } else if (o0.isRealVector()) {
        if (o1.isMatrix() != null) {
          RealMatrix m1 = o1.toRealMatrix();
          if (m1 != null) {
            RealVector v0 = o0.toRealVector();
            return new ASTRealVector(m1.preMultiply(v0), false);
          }
        } else if (o1.isVector() != (-1)) {
          RealVector v1 = o1.toRealVector();
          if (v1 != null) {
            RealVector v0 = o0.toRealVector();
            return F.num(v0.dotProduct(v1));
          }
        }
      }

      if (o1.isRealMatrix()) {
        if (o0.isMatrix() != null) {
          RealMatrix m0 = o0.toRealMatrix();
          if (m0 != null) {
            RealMatrix m1 = o1.toRealMatrix();
            return new ASTRealMatrix(m0.multiply(m1), false);
          }
        } else if (o0.isVector() != (-1)) {
          RealVector v0 = o0.toRealVector();
          if (v0 != null) {
            RealMatrix m1 = o1.toRealMatrix();
            return new ASTRealVector(m1.preMultiply(v0), false);
          }
        }
      } else if (o1.isRealVector()) {
        if (o0.isMatrix() != null) {
          RealMatrix m0 = o0.toRealMatrix();
          if (m0 != null) {
            RealVector m1 = o1.toRealVector();
            return new ASTRealVector(m0.operate(m1), false);
          }
        } else if (o0.isVector() != (-1)) {
          RealVector v0 = o0.toRealVector();
          if (v0 != null) {
            RealVector v1 = o1.toRealVector();
            if (v0.getDimension() == v1.getDimension()) {
              return F.num(v0.dotProduct(v1));
            }
          }
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr numericEval(final IAST ast, EvalEngine engine) {
      return evaluate(ast, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.FLAT, Attribute.ONEIDENTITY);
    }
  }

  /**
   * The number of eigenvalues the optional second argument of <code>Eigenvalues</code>,
   * <code>Eigenvectors</code> or <code>Eigensystem</code> asks for.
   *
   * @return <code>-1</code> without a second argument, or {@link Config#INVALID_INT} after the
   *         message for a second argument which is no machine integer
   */
  private static int eigenvalueCount(IAST ast, EvalEngine engine) {
    if (ast.argSize() <= 1) {
      return -1;
    }
    int n = ast.arg2().toIntDefault();
    if (F.isNotPresent(n)) {
      // Sequence specification (+n,-n,{+n},{-n},{m,n}) or {m,n,s} expected at position `2` in
      // `1`.
      Errors.printMessage(ast.topHead(), "seqs", F.List(ast, F.C2), engine);
    }
    return n;
  }

  /**
   * The evaluator of a function with the forms of <code>Eigenvalues</code>,
   * <code>Eigenvectors</code> and <code>Eigensystem</code>:
   * <ul>
   * <li>the option <code>Method</code>, which doesn't change the result, is dropped,
   * <li><code>{m}</code> is the matrix <code>m</code>,
   * <li><code>{a, b}</code> is the generalized problem <code>a.v == x*b.v</code>,
   * <li>the second argument is a sequence specification as for <code>Take</code>.
   * </ul>
   */
  private abstract static class AbstractEigenFunction extends AbstractMatrix1Expr {
    /** The word for the taken items in the message <code>take</code>. */
    private final String items;

    AbstractEigenFunction(String items) {
      this.items = items;
    }

    /** Evaluate the call with a matrix, which has at most a machine integer as second argument. */
    protected abstract IExpr evaluateMatrix(IAST ast, EvalEngine engine);

    /** The result for the given eigenvalues and eigenvectors. */
    protected abstract IExpr select(IAST values, IAST vectors);

    /** The eigenvalues and the eigenvectors of a result of the function. */
    protected abstract IAST[] split(IExpr result);

    /** Take the positions of the sequence specification out of the complete result. */
    private @AllowNIL IExpr take(IExpr result, IAST ast, int[] spec, EvalEngine engine) {
      if (!result.isList()) {
        return F.NIL;
      }
      IAST[] parts = split(result);
      int total = parts[0] == null ? parts[1].argSize() : parts[0].argSize();
      int from = spec[0] < 0 ? total + 1 + spec[0] : spec[0];
      int to = spec[1] < 0 ? total + 1 + spec[1] : spec[1];
      int step = spec[2];
      if (spec[0] < -total || spec[1] < -total
          || (step > 0 ? (from < 1 || from > total + 1 || to < 0 || to > total)
              : (from < 0 || from > total || to < 1 || to > total + 1))) {
        // Cannot take `1` `2` through `3` out of the total of `4` `1`.
        return Errors.printMessage(ast.topHead(), "take",
            F.List(F.stringx(items), F.ZZ(spec[0]), F.ZZ(spec[1]), F.ZZ(total)), engine);
      }
      IASTAppendable values = F.ListAlloc();
      IASTAppendable vectors = F.ListAlloc();
      for (int i = from; step > 0 ? i <= to : i >= to; i += step) {
        if (parts[0] != null) {
          values.append(parts[0].get(i));
        }
        if (parts[1] != null) {
          vectors.append(parts[1].get(i));
        }
      }
      return select(values, vectors);
    }

    /**
     * The numbers <code>{first, last, step}</code> of a sequence specification <code>n</code>,
     * <code>-n</code>, <code>{n}</code>, <code>{m, n}</code> or <code>{m, n, s}</code>.
     *
     * @return <code>null</code> if <code>spec</code> is no such specification
     */
    private static int[] sequenceSpec(IExpr spec) {
      if (!spec.isList()) {
        int n = spec.toIntDefault();
        if (F.isNotPresent(n)) {
          return null;
        }
        return n >= 0 ? new int[] {1, n, 1} : new int[] {n, -1, 1};
      }
      int size = spec.argSize();
      if (size < 1 || size > 3) {
        return null;
      }
      int first = spec.first().toIntDefault();
      int last = size == 1 ? first : spec.second().toIntDefault();
      int step = size == 3 ? ((IAST) spec).arg3().toIntDefault() : 1;
      if (F.isNotPresent(first) || F.isNotPresent(last) || F.isNotPresent(step) || step == 0) {
        return null;
      }
      return new int[] {first, last, step};
    }

    /** The pair of square matrices of the same dimension, or <code>null</code>. */
    private static IAST pencil(IExpr arg1) {
      if (!arg1.isList2()) {
        return null;
      }
      int[] dimA = arg1.first().isMatrix(false);
      int[] dimB = arg1.second().isMatrix(false);
      if (dimA == null || dimB == null || dimA[0] != dimA[1] || dimB[0] != dimB[1]
          || dimA[0] != dimB[0]) {
        return null;
      }
      return (IAST) arg1;
    }

    private static boolean isSquareMatrix(IExpr expr) {
      int[] dim = expr.isMatrix(false);
      return dim != null && dim[0] == dim[1] && dim[0] > 0
          && ((IAST) expr.normal(false)).forAll(row -> ((IAST) row).forAll(x -> !x.isList()));
    }

    private static boolean isInvertibleNumber(IExpr det) {
      return det.isNumber() && !det.isZero() && !(det.isInexactNumber()
          && F.isZero(EvalEngine.get().evalDouble(F.Abs(det)), Config.DEFAULT_ROOTS_CHOP_DELTA));
    }

    /**
     * The eigenvalues <code>x</code> of <code>a.v == x*b.v</code> for a machine pencil with a
     * singular <code>b</code>: the reciprocals of the eigenvalues of <code>Inverse(a).b</code>, and
     * <code>Infinity</code> for its zero eigenvalues, by decreasing size.
     */
    private @AllowNIL IExpr singularPencil(IAST pencil, EvalEngine engine) {
      if (pencil.isFree(x -> x.isInexactNumber(), false)
          || !isInvertibleNumber(engine.evaluate(F.Det(pencil.arg1())))) {
        return F.NIL;
      }
      IExpr system = engine.evaluate(F.Eigensystem(LinearAlgebraUtil.dotTogether(engine,
          F.Inverse(pencil.arg1()), pencil.arg2())));
      if (!system.isList2() || !system.first().isList() || !system.second().isList()) {
        return F.NIL;
      }
      IAST mus = (IAST) system.first();
      IAST vectors = (IAST) system.second();
      int n = mus.argSize();
      double[] sizes = new double[n];
      double largest = 0.0;
      for (int i = 0; i < n; i++) {
        sizes[i] = engine.evalDouble(F.Abs(mus.get(i + 1)));
        largest = Math.max(largest, sizes[i]);
      }
      Integer[] order = new Integer[n];
      for (int i = 0; i < n; i++) {
        order[i] = i;
      }
      final double[] magnitude = sizes;
      Arrays.sort(order, (i, j) -> Double.compare(magnitude[i], magnitude[j]));
      double limit = 1.0e-12 * largest;
      IASTAppendable values = F.ListAlloc(n);
      IASTAppendable sortedVectors = F.ListAlloc(n);
      for (int i : order) {
        values.append(sizes[i] <= limit ? F.CInfinity : mus.get(i + 1).inverse());
        sortedVectors.append(vectors.get(i + 1));
      }
      return select(values, sortedVectors);
    }

    /**
     * Whether the second argument is a sequence specification which is taken from the complete
     * result: all except a number of items which a single matrix has. <code>Eigenvalues</code> selects
     * any number itself.
     */
    private static boolean isSequenceForm(IAST ast) {
      if (!ast.isAST2()) {
        return false;
      }
      IExpr spec = ast.arg2();
      return !spec.isInteger() || pencil(ast.arg1()) != null || ast.topHead() != S.Eigenvalues && (spec.isNegative()
          || isSquareMatrix(ast.arg1()) && spec.toIntDefault() > ast.arg1().argSize());
    }

    /** The result of one of the forms in the description of the class, or {@link F#NIL}. */
    private @AllowNIL IExpr evaluateForms(final IAST ast, EvalEngine engine) {
      int method = optionPosition(ast, S.Method);
      if (method > 0) {
        return engine.evaluate(ast.removeAtClone(method));
      }
      int zeroTest = optionPosition(ast, S.ZeroTest);
      if (zeroTest > 0) {
        IExpr test = ast.get(zeroTest).second();
        IAST call = ast.removeAtClone(zeroTest);
        if (test == S.Automatic) {
          return engine.evaluate(call);
        }
        return zeroTestGroups(call, test, engine);
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isList1() && isSquareMatrix(arg1.first())) {
        return engine.evaluate(ast.setAtCopy(1, arg1.first()));
      }
      IAST pencil = pencil(arg1);
      if (ast.isAST2() && ast.arg2().isAST(S.UpTo, 2) && (pencil != null || isSquareMatrix(arg1))) {
        // at most as many as the matrix has rows
        final IExpr count = ast.arg2().first();
        final int size = pencil != null ? pencil.arg1().argSize() : arg1.argSize();
        if (count.isInfinity() || (count.isInteger() && !count.isNegative())) {
          final int n = count.isInfinity() ? size : count.toIntDefault(size);
          return engine.evaluate(ast.setAtCopy(2, F.ZZ(Math.min(n, size))));
        }
      }
      if (isSequenceForm(ast)) {
        if (pencil == null && !isSquareMatrix(arg1)) {
          // prints the message for the first argument
          checkMatrixDimensions(arg1);
          return F.NIL;
        }
        int[] spec = sequenceSpec(ast.arg2());
        if (spec == null) {
          // Sequence specification (+n,-n,{+n},{-n},{m,n}) or {m,n,s} expected at position `2` in
          // `1`.
          return Errors.printMessage(ast.topHead(), "seqs", F.List(ast, F.C2), engine);
        }
        return take(engine.evaluate(F.unaryAST1(ast.topHead(), arg1)), ast, spec, engine);
      }
      if (pencil == null) {
        return F.NIL;
      }
      IExpr det = engine.evaluate(F.Det(pencil.arg2()));
      if (isInvertibleNumber(det)) {
        IExpr product = LinearAlgebraUtil.dotTogether(engine, F.Inverse(pencil.arg2()),
            pencil.arg1());
        return product.isMatrix(false) == null ? F.NIL : engine.evaluate(ast.setAtCopy(1, product));
      }
      return singularPencil(pencil, engine);
    }

    /**
     * The eigensystem of a square matrix with the eigenvalues <code>l1, l2</code> in one group
     * when <code>test(l1-l2)</code> is <code>True</code>, and with groups linked by a common
     * eigenvalue merged. The vectors of a group of <code>m</code> eigenvalues are the null space
     * of <code>matrix - l*IdentityMatrix(n)</code> under the test, <code>l</code> the group's first
     * eigenvalue, not normalized (numeric for an inexact matrix) and padded with zero vectors to
     * <code>m</code>. A single eigenvalue, or a group whose null space is empty, keeps the vectors
     * of the decomposition. A second argument is applied after the grouping.
     */
    private @AllowNIL IExpr zeroTestGroups(IAST call, IExpr test, EvalEngine engine) {
      IExpr matrix = call.arg1();
      int[] dim = matrix.isMatrix(false);
      if (dim == null || dim[0] != dim[1]) {
        return engine.evaluate(call);
      }
      final boolean inexact = !matrix.isFree(x -> x.isInexactNumber(), false);
      IExpr system = engine.evaluate(F.Eigensystem(matrix));
      if (!system.isList2() || !system.first().isList() || !system.second().isList()
          || system.first().argSize() != system.second().argSize()) {
        return F.NIL;
      }
      IAST values = (IAST) system.first();
      IASTMutable vectors = ((IAST) system.second()).copy();
      int n = values.argSize();
      int[] parent = new int[n];
      for (int i = 0; i < n; i++) {
        parent[i] = i;
      }
      for (int i = 0; i < n; i++) {
        for (int j = i + 1; j < n; j++) {
          engine.checkTimeLimit();
          if (engine.evalTrue(F.unaryAST1(test, F.Subtract(values.get(i + 1), values.get(j + 1))))) {
            int ri = root(parent, i);
            int rj = root(parent, j);
            if (ri != rj) {
              parent[Math.max(ri, rj)] = Math.min(ri, rj);
            }
          }
        }
      }
      for (int first = 0; first < n; first++) {
        if (root(parent, first) != first) {
          continue;
        }
        List<Integer> members = new ArrayList<Integer>();
        for (int i = first; i < n; i++) {
          if (root(parent, i) == first) {
            members.add(i);
          }
        }
        if (members.size() < 2) {
          continue;
        }
        IExpr nullSpace = engine.evaluate(F.binaryAST2(S.NullSpace,
            F.Subtract(matrix, F.Times(values.get(first + 1), F.IdentityMatrix(dim[0]))),
            F.Rule(S.ZeroTest, test)));
        if (!nullSpace.isList() || nullSpace.argSize() == 0) {
          continue;
        }
        for (int t = 0; t < members.size(); t++) {
          IExpr vector = t >= nullSpace.argSize() ? F.constantArray(inexact ? F.CD0 : F.C0, dim[0])
              : inexact ? engine.evaluate(F.N(nullSpace.getAt(t + 1))) : nullSpace.getAt(t + 1);
          vectors.set(members.get(t) + 1, vector);
        }
      }
      IExpr result = select(values, vectors);
      if (call.argSize() < 2 || call.arg2().isRuleAST()) {
        return result;
      }
      int[] spec = sequenceSpec(call.arg2());
      if (spec == null) {
        // Sequence specification (+n,-n,{+n},{-n},{m,n}) or {m,n,s} expected at position `2` in
        // `1`.
        return Errors.printMessage(call.topHead(), "seqs", F.List(call, F.C2), engine);
      }
      return take(result, call, spec, engine);
    }

    private static int root(int[] parent, int i) {
      while (parent[i] != i) {
        i = parent[i];
      }
      return i;
    }

    /**
     * The position of the option <code>name -&gt; ...</code> among the options behind the first
     * argument (and the second one, if it isn't an option).
     *
     * @return <code>-1</code> if there is no such option
     */
    private static int optionPosition(IAST ast, ISymbol name) {
      for (int i = ast.argSize(); i >= 2 && ast.get(i).isRuleAST(); i--) {
        if (ast.get(i).first() == name) {
          return i;
        }
      }
      return -1;
    }

    /** The number of options <code>Method</code> and <code>ZeroTest</code> behind the arguments. */
    private static int optionCount(IAST ast) {
      int count = 0;
      for (int i = ast.argSize(); i >= 2 && ast.get(i).isRuleAST(); i--) {
        IExpr name = ast.get(i).first();
        if (name == S.Method || name == S.ZeroTest) {
          count++;
        }
      }
      return count;
    }

    /**
     * <code>Eigenvalues</code> has no option <code>ZeroTest</code>: print the message for one.
     *
     * @return <code>true</code> if the call stays unevaluated
     */
    private static boolean rejectsZeroTest(IAST ast, EvalEngine engine) {
      int zeroTest = ast.topHead() == S.Eigenvalues ? optionPosition(ast, S.ZeroTest) : -1;
      if (zeroTest > 0) {
        // Unknown option `1` in `2`.
        Errors.printUnknownOption(S.Eigenvalues, ast.get(zeroTest), ast, engine);
        return true;
      }
      return false;
    }

    @Override
    public final @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (rejectsZeroTest(ast, engine)) {
        return F.NIL;
      }
      IExpr result = evaluateForms(ast, engine);
      if (result.isPresent() || isSequenceForm(ast) || optionPosition(ast, S.ZeroTest) > 0) {
        return result;
      }
      final IAST call = ast.arg1().isSparseArray() && ast.arg1().isMatrix() != null
          ? ast.setAtCopy(1, ast.arg1().normal(false))
          : ast;
      return ApfloatMatrices.isSquareMatrix(call.arg1()) ? arbitraryPrecision(call, engine)
          : evaluateMatrix(call, engine);
    }

    /**
     * The result for a square matrix with arbitrary-precision numbers, in their precision.
     */
    private @AllowNIL IExpr arbitraryPrecision(IAST ast, EvalEngine engine) {
      final int maxValues = eigenvalueCount(ast, engine);
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      final boolean withVectors = ast.topHead() != S.Eigenvalues;
      IAST system = zeroMatrixEigensystem(ast.arg1());
      if (system.isNIL()) {
        system = ApfloatMatrices.eigensystem(ast.arg1(), withVectors, ast.topHead());
        if (system.isNIL()) {
          return F.NIL;
        }
      }
      IAST values = (IAST) system.arg1();
      if (ast.argSize() < 2) {
        return select(values, (IAST) system.arg2());
      }
      if (!withVectors) {
        return Eigenvalues.takeEigenvalues(values, maxValues);
      }
      final int size = Math.min(maxValues, values.argSize()) + 1;
      return select(values.subList(1, size), ((IAST) system.arg2()).subList(1, size));
    }

    @Override
    public final @AllowNIL IExpr numericEval(final IAST ast, EvalEngine engine) {
      if (rejectsZeroTest(ast, engine)) {
        return F.NIL;
      }
      IExpr result = evaluateForms(ast, engine);
      if (result.isPresent() || isSequenceForm(ast) || optionPosition(ast, S.ZeroTest) > 0) {
        return result;
      }
      if (ApfloatMatrices.isSquareMatrix(ast.arg1())) {
        return arbitraryPrecision(ast, engine);
      }
      if (engine.isArbitraryMode() && isMachineMatrix(ast.arg1())) {
        // a machine matrix in an arbitrary precision evaluation keeps its machine results
        if (checkMatrixDimensions(ast.arg1()) == null) {
          return F.NIL;
        }
        try {
          RealMatrix matrix = ast.arg1().toRealMatrix();
          if (matrix != null) {
            return realMatrixEval(matrix, engine, ast);
          }
          FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(ast.arg1());
          return complexMatrix == null ? F.NIL : matrixComplexEval(complexMatrix, ast);
        } catch (MathRuntimeException mre) {
          return F.NIL;
        }
      }
      return super.numericEval(ast, engine);
    }

    /** A list of rows of numbers with at least one machine number. */
    private static boolean isMachineMatrix(IExpr arg1) {
      if (!arg1.isListOfLists()) {
        return false;
      }
      IAST rows = (IAST) arg1;
      return rows.forAll(row -> ((IAST) row).forAll(x -> x.isNumber()))
          && rows.exists(row -> ((IAST) row).exists(x -> x.isMachineNumber()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      int options = optionCount(ast);
      return options == 0 ? ARGS_1_2 : new int[] {1, 2 + options};
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "take",
          F.stringx("Cannot take `1` `2` through `3` out of the total of `4` `1`."));
      setOptions(newSymbol, newSymbol == S.Eigenvalues ? F.list(F.Rule(S.Method, S.Automatic))
          : F.list(F.Rule(S.Method, S.Automatic), F.Rule(S.ZeroTest, S.Automatic)));
    }
  }

  /**
   * The eigenvectors of a real machine matrix for its eigenvalues, if one of those isn't real: the
   * inverse iteration of a complex matrix, which is more accurate than the decomposition, with the
   * rounding noise of the components removed.
   *
   * @param count the number of eigenvectors
   * @return {@link F#NIL} if all the eigenvalues are real
   */
  private static IAST nonRealEigenvectors(RealMatrix matrix, Complex[] values, int count) {
    boolean real = true;
    for (Complex value : values) {
      // the eigenvalues of a defective matrix scatter with small imaginary parts
      real &= Math.abs(value.getImaginary()) <= DEFECTIVE_SCATTER * value.norm();
    }
    if (real) {
      return F.NIL;
    }
    return inverseIterationEigenvectors(matrix, values, count);
  }

  /**
   * The first <code>count</code> eigenvectors of a real machine matrix for its eigenvalues by
   * inverse iteration, with the rounding noise of the components removed.
   */
  private static IAST inverseIterationEigenvectors(RealMatrix matrix, Complex[] values,
      int count) {
    final int n = matrix.getRowDimension();
    FieldMatrix<Complex> complexMatrix =
        MatrixUtils.createFieldMatrix(ComplexField.getInstance(), n, n);
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        complexMatrix.setEntry(i, j, new Complex(matrix.getEntry(i, j)));
      }
    }
    final Complex[][] vectors = complexEigenvectors(complexMatrix, values);
    return F.mapRange(0, count, i -> F.mapRange(0, n, j -> {
      Complex c = vectors[i][j];
      double re = F.isZero(c.getReal(), EIGENVECTOR_CHOP) ? 0.0 : c.getReal();
      double im = F.isZero(c.getImaginary(), EIGENVECTOR_CHOP) ? 0.0 : c.getImaginary();
      return im == 0.0 ? F.num(re) : F.complexNum(re, im);
    }));
  }

  /**
   * The complex eigen decomposition of <code>matrix</code> with the default tolerances, the
   * eigenvalues ordered by descending norm.
   */
  private static ComplexEigenDecomposition orderedEigenDecomposition(RealMatrix matrix) {
    return new OrderedComplexEigenDecomposition(matrix, //
        ComplexEigenDecomposition.DEFAULT_EIGENVECTORS_EQUALITY, //
        ComplexEigenDecomposition.DEFAULT_EPSILON, //
        Config.DEFAULT_EPSILON_AV_VD_CHECK, // ComplexEigenDecomposition.DEFAULT_EPSILON_AV_VD_CHECK
        Comparators.COMPLEX_NORM_REVERSE_COMPARATOR);
  }

  /**
   * The first <code>maxValues</code> numeric eigenvalues as a list, a value with a zero imaginary
   * part as a real number.
   *
   * @param maxValues the number of values, or a negative number for all of them
   */
  private static IAST complexToList(final Complex[] values, int maxValues) {
    int size = values.length;
    if (maxValues >= 0 && maxValues < size) {
      size = maxValues;
    }
    return F.mapRange(0, size, (int i) -> {
      if (F.isZero(values[i].getImaginary())) {
        return F.num(values[i].getReal());
      }
      return F.complexNum(values[i].getReal(), values[i].getImaginary());
    });
  }

  /**
   * The eigenvalues of a complex machine matrix by descending norm; eigenvalues of the same norm by
   * ascending imaginary part.
   */
  private static Complex[] sortedComplexEigenvalues(FieldMatrix<Complex> matrix) {
    Complex[] values = ComplexSchurForm.of(matrix).eigenvalues();
    values = reordered(values, complexEigenvalueOrder(values));
    if (Eigenvalues.isHermitian(matrix)) {
      // the eigenvalues of a Hermitian matrix are real: drop the rounding noise of the imaginary
      // parts
      for (int i = 0; i < values.length; i++) {
        values[i] = new Complex(values[i].getReal());
      }
    }
    return values;
  }

  /**
   * The indices of the eigenvalues of a complex matrix by descending norm; the ones of the same
   * norm by ascending imaginary part. Equal values keep their order.
   */
  private static int[] complexEigenvalueOrder(Complex[] values) {
    Integer[] order = new Integer[values.length];
    Arrays.setAll(order, i -> i);
    Arrays.sort(order, (a, b) -> Double.compare(values[b].norm(), values[a].norm()));
    int start = 0;
    for (int i = 1; i <= order.length; i++) {
      if (i == order.length || values[order[i - 1]].norm()
          - values[order[i]].norm() > EIGENVALUE_CLUSTER * values[order[start]].norm()) {
        Arrays.sort(order, start, i, Comparator.comparingDouble(k -> values[k].getImaginary()));
        start = i;
      }
    }
    return Arrays.stream(order).mapToInt(Integer::intValue).toArray();
  }

  /** The solution of <code>solver</code> is iterated in {@link #inverseIteration}. */
  private static final int INVERSE_ITERATIONS = 4;

  /**
   * The distance of an eigenvalue and the shift of the inverse iteration, relative to the scale.
   */
  private static final double INVERSE_ITERATION_SHIFT = 1.0e-10;

  /** Eigenvalues within this distance relative to the scale are treated as the same eigenvalue. */
  private static final double EIGENVALUE_CLUSTER = 1.0e-8;

  /** The imaginary part of a real eigenvalue relative to its norm, for a defective matrix. */
  private static final double DEFECTIVE_SCATTER = 1.0e-6;

  /**
   * The indices of <code>values</code> in the order of the eigenvalues: by descending norm, among
   * equal norms a non-real value before a real one, then the smaller real part and then the larger
   * imaginary part first. Equal values keep their order.
   */
  private static int[] descendingNormOrder(Complex[] values) {
    // a stable insertion sort
    int[] order = new int[values.length];
    for (int i = 0; i < order.length; i++) {
      int j = i;
      while (j > 0 && precedes(values[i], values[order[j - 1]])) {
        order[j] = order[j - 1];
        j--;
      }
      order[j] = i;
    }
    return order;
  }

  /** Whether the eigenvalue <code>a</code> comes before <code>b</code>. */
  private static boolean precedes(Complex a, Complex b) {
    final double normA = a.norm();
    final double normB = b.norm();
    if (normA != normB) {
      return normA > normB;
    }
    final boolean realA = a.getImaginary() == 0.0;
    final boolean realB = b.getImaginary() == 0.0;
    if (realA != realB) {
      return realB;
    }
    if (a.getReal() != b.getReal()) {
      return a.getReal() < b.getReal();
    }
    return a.getImaginary() > b.getImaginary();
  }

  /**
   * Test if one of the first <code>count</code> eigenvectors of the decomposition is a zero vector
   * of a simple eigenvalue: the decomposition misses the eigenvector of an eigenvalue close to
   * another one, which inverse iteration finds. A zero vector of a repeated
   * eigenvalue - identical to another one as a machine number - stands for the missing
   * eigenvector of a defective eigenvalue.
   */
  private static boolean hasZeroEigenvector(ComplexEigenDecomposition ced, int count) {
    Complex[] values = ced.getEigenvalues();
    for (int j = 0; j < count; j++) {
      FieldVector<Complex> vector = ced.getEigenvector(j);
      boolean zero = true;
      for (int i = 0; i < vector.getDimension(); i++) {
        if (!vector.getEntry(i).isZero()) {
          zero = false;
          break;
        }
      }
      if (zero) {
        boolean repeated = false;
        for (int i = 0; i < values.length; i++) {
          if (i != j && isSameMachineNumber(values[i], values[j])) {
            repeated = true;
            break;
          }
        }
        if (!repeated) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The rows of the largest matrix whose eigensystem is checked by {@link #checkedEigensystem}: the
   * calculation with more digits takes up to about a second for this size.
   */
  private static final int MAX_CHECKED_EIGENSYSTEM = 20;

  /** Eigenvalues within this distance relative to the size of the matrix may be a repeated one. */
  private static final double REPEATED_SCATTER = 1.0e-4;

  /**
   * A unit eigenvector whose distance from the span of the earlier ones is below this size is only
   * kept, if the matrix has no eigenvector further away.
   */
  private static final double CLOSE_EIGENVECTORS = 0.05;

  /** The relative size of a singular value which is zero up to rounding errors. */
  private static final double ZERO_SINGULAR_VALUE = 1.0e-14;

  /**
   * The first <code>maxValues</code> (all for a negative number) eigenvalues and eigenvectors of a
   * real machine matrix, see {@link #checkedEigensystem}.
   */
  private static IAST[] machineEigensystem(RealMatrix matrix, int maxValues, EvalEngine engine) {
    if (matrix.getRowDimension() > MAX_CHECKED_EIGENSYSTEM) {
      return decomposedEigensystem(matrix, maxValues, engine);
    }
    return checkedEigensystem(complexEntries(matrix), maxValues,
        () -> decomposedEigensystem(matrix, -1, engine), LinearAlgebra::descendingNormOrder);
  }

  /**
   * The first <code>maxValues</code> (all for a negative number) eigenvalues and eigenvectors of a
   * complex machine matrix, see {@link #checkedEigensystem}.
   */
  private static IAST[] machineEigensystem(FieldMatrix<Complex> matrix, int maxValues) {
    if (matrix.getRowDimension() > MAX_CHECKED_EIGENSYSTEM) {
      return decomposedEigensystem(matrix, maxValues);
    }
    return checkedEigensystem(matrix.getData(), maxValues,
        () -> decomposedEigensystem(matrix, -1), LinearAlgebra::complexEigenvalueOrder);
  }

  /**
   * The eigensystem of a machine matrix from <code>decomposition</code>, if its vectors are
   * accurate and as many as the matrix has. The iterations behind the decomposition may not
   * converge for a repeated eigenvalue, or give it wrong or too few vectors; then the eigensystem
   * is computed with more digits.
   *
   * @param matrix the entries of the matrix
   * @param decomposition all the eigenvalues and eigenvectors, or an exception
   * @param order the order of the eigenvalues
   */
  private static IAST[] checkedEigensystem(Complex[][] matrix, int maxValues,
      Supplier<IAST[]> decomposition, Function<Complex[], int[]> order) {
    IAST[] system = null;
    RuntimeException failure = null;
    try {
      system = decomposition.get();
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      failure = rex;
    }
    if (system == null || !isCompleteEigensystem(matrix, system[0], system[1])) {
      ApfloatMatrices.MachineEigensystem accurate = ApfloatMatrices.machineEigensystem(matrix);
      if (accurate != null) {
        int[] positions = order.apply(accurate.values());
        system = new IAST[] {complexToList(reordered(accurate.values(), positions), -1),
            F.mapRange(0, positions.length,
                i -> Convert.complexValues2List(accurate.vectors()[positions[i]]))};
      }
    }
    if (system == null) {
      throw failure;
    }
    if (maxValues < 0 || maxValues >= system[0].argSize()) {
      return system;
    }
    return new IAST[] {system[0].subList(1, maxValues + 1), system[1].subList(1, maxValues + 1)};
  }

  /**
   * Whether the <code>vectors</code> are eigenvectors of the eigenvalues <code>values</code> up to
   * rounding errors, and as many independent ones as <code>matrix</code> has for each repeated
   * eigenvalue.
   */
  private static boolean isCompleteEigensystem(Complex[][] matrix, IAST values, IAST vectors) {
    final int n = matrix.length;
    final double scale = largestEntry(matrix);
    Complex[] eigenvalues = new Complex[n];
    Complex[][] eigenvectors = new Complex[n][n];
    for (int k = 0; k < n; k++) {
      eigenvalues[k] = values.get(k + 1).evalfc();
      for (int i = 0; i < n; i++) {
        eigenvectors[k][i] = vectors.getPart(k + 1, i + 1).evalfc();
      }
      if (!(residual(matrix, eigenvalues[k], eigenvectors[k]) <= EIGENVECTOR_RESIDUAL * n * scale)) {
        return false;
      }
    }
    boolean[] checked = new boolean[n];
    for (int k = 0; k < n; k++) {
      if (checked[k]) {
        continue;
      }
      int multiplicity = 0;
      Complex sum = Complex.ZERO;
      List<Complex[]> basis = new ArrayList<Complex[]>();
      for (int i = k; i < n; i++) {
        if (!checked[i]
            && eigenvalues[i].subtract(eigenvalues[k]).norm() <= REPEATED_SCATTER * scale) {
          checked[i] = true;
          multiplicity++;
          sum = sum.add(eigenvalues[i]);
          projectOut(eigenvectors[i], basis);
          if (norm(eigenvectors[i]) > CLOSE_EIGENVECTORS) {
            basis.add(normalizeComplexVector(eigenvectors[i]));
          }
        }
      }
      if (basis.size() < multiplicity
          && basis.size() < nullity(matrix, sum.divide(multiplicity), scale)) {
        return false;
      }
    }
    return true;
  }

  /** The largest absolute value of the entries of <code>matrix</code>. */
  private static double largestEntry(Complex[][] matrix) {
    double largest = 0.0;
    for (Complex[] row : matrix) {
      for (Complex entry : row) {
        largest = Math.max(largest, entry.norm());
      }
    }
    return largest;
  }

  /** The rounding error of the computed eigenvalues of <code>matrix</code>. */
  private static double eigenvalueRounding(Complex[][] matrix) {
    return matrix.length * Math.ulp(largestEntry(matrix));
  }

  /** The norm of <code>matrix.vector - value*vector</code>. */
  private static double residual(Complex[][] matrix, Complex value, Complex[] vector) {
    double norm = 0.0;
    for (int i = 0; i < vector.length; i++) {
      Complex sum = value.multiply(vector[i]).negate();
      for (int j = 0; j < vector.length; j++) {
        sum = sum.add(matrix[i][j].multiply(vector[j]));
      }
      norm = Math.hypot(norm, sum.norm());
    }
    return norm;
  }

  /**
   * The dimension of the null space of <code>matrix - value*IdentityMatrix(n)</code> up to rounding
   * errors.
   *
   * @param scale the size of the matrix
   */
  private static int nullity(Complex[][] matrix, Complex value, double scale) {
    final int n = matrix.length;
    // the complex matrix x+I*y as the real one {{x,-y},{y,x}}
    RealMatrix shifted = MatrixUtils.createRealMatrix(2 * n, 2 * n);
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        Complex entry = i == j ? matrix[i][j].subtract(value) : matrix[i][j];
        shifted.setEntry(i, j, entry.getReal());
        shifted.setEntry(n + i, n + j, entry.getReal());
        shifted.setEntry(n + i, j, entry.getImaginary());
        shifted.setEntry(i, n + j, -entry.getImaginary());
      }
    }
    int zeros = 0;
    for (double x : new org.hipparchus.linear.SingularValueDecomposition(shifted)
        .getSingularValues()) {
      if (x <= ZERO_SINGULAR_VALUE * n * scale) {
        zeros++;
      }
    }
    return zeros / 2;
  }

  /** The Euclidean norm of <code>vector</code>. */
  private static double norm(Complex[] vector) {
    double norm = 0.0;
    for (Complex c : vector) {
      norm = Math.hypot(norm, c.norm());
    }
    return norm;
  }

  /**
   * The first <code>maxValues</code> (all for a negative number) eigenvalues and eigenvectors of a
   * complex machine matrix from the Schur form and inverse iteration, a vector which depends on the
   * earlier ones of an identical eigenvalue replaced by a zero vector.
   */
  private static IAST[] decomposedEigensystem(FieldMatrix<Complex> matrix, int maxValues) {
    Complex[][] entries = matrix.getData();
    int[] positions = triangularDiagonalOrder(entries);
    if (positions != null) {
      return triangularEigensystem(entries, positions, maxValues, false);
    }
    Complex[] values = sortedComplexEigenvalues(matrix);
    IAST valueList = complexToList(values, maxValues);
    return new IAST[] {valueList, zeroDependentEigenvectors(valueList,
        complexEigenvectorList(matrix, values, maxValues), eigenvalueRounding(entries))};
  }

  /**
   * The first <code>maxValues</code> (all for a negative number) eigenvalues and eigenvectors of a
   * real machine matrix, a vector which depends on the earlier ones of an identical eigenvalue
   * replaced by a zero vector.
   *
   * <p>
   * The complex decomposition gives a zero vector for an eigenvalue close to another one. The
   * non-symmetric decomposition finds that vector, unless it rounds the close eigenvalues to one
   * number; then inverse iteration with the eigenvalues of the complex decomposition does.
   */
  private static IAST[] decomposedEigensystem(RealMatrix matrix, int maxValues,
      EvalEngine engine) {
    Complex[][] entries = complexEntries(matrix);
    int[] positions = triangularDiagonalOrder(entries);
    if (positions != null) {
      return triangularEigensystem(entries, positions, maxValues, true);
    }
    final double rounding = eigenvalueRounding(entries);
    Complex[] values = null;
    try {
      ComplexEigenDecomposition ced = orderedEigenDecomposition(matrix);
      values = ced.getEigenvalues();
      IAST valueList = complexToList(values, maxValues);
      int count = valueList.argSize();
      IAST vectors = nonRealEigenvectors(matrix, values, count);
      if (vectors.isPresent()) {
        return new IAST[] {valueList, vectors};
      }
      if (!hasZeroEigenvector(ced, count)) {
        vectors = F.mapRange(0, count,
            j -> S.Normalize.of(engine, Convert.complexVector2List(ced.getEigenvector(j))));
        return new IAST[] {valueList, zeroDependentEigenvectors(valueList,
            independentEigenvectors(matrix, values, vectors), rounding)};
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      values = null;
    }
    if (values == null) {
      IAST[] symmetric = symmetricMachineEigensystem(matrix, maxValues, true, engine);
      if (symmetric != null) {
        return symmetric;
      }
    }
    EigenDecompositionNonSymmetric edns = new EigenDecompositionNonSymmetric(matrix);
    Complex[] ednsValues = edns.getEigenvalues();
    if (values != null && identicalPairs(ednsValues) > identicalPairs(values)) {
      IAST valueList = complexToList(values, maxValues);
      return new IAST[] {valueList, zeroDependentEigenvectors(valueList,
          inverseIterationEigenvectors(matrix, values, valueList.argSize()), rounding)};
    }
    int[] order = descendingNormOrder(ednsValues);
    IAST valueList = complexToList(reordered(ednsValues, order), maxValues);
    return new IAST[] {valueList, zeroDependentEigenvectors(valueList,
        F.mapRange(0, valueList.argSize(), j -> S.Normalize.of(engine,
            Convert.complexVector2List(edns.getEigenvector(order[j])))), rounding)};
  }

  /** The smallest singular value of the unit eigenvectors of one eigenvalue which are kept. */
  private static final double ILL_CONDITIONED_EIGENVECTORS = 1.0e-3;

  /** The relative size of a singular value or of a difference which is rounding noise. */
  private static final double EIGENSPACE_NOISE = 1.0e-10;

  /** The size of an eigenvalue relative to the norm of the matrix which is rounding noise. */
  private static final double ZERO_EIGENVALUE = 1.0e-14;

  /**
   * The unit <code>vectors</code> of the ordered eigenvalues <code>values</code> of a real matrix,
   * where the ones of a repeated real eigenvalue are replaced by an orthonormal basis of its
   * eigenspace if they are dependent or nearly so: the decomposition finds each of them from
   * another start vector, which gives three vectors of a plane for the eigenvalue 0 of
   * <code>{{1,1,0},{1,1,0},{0,0,0}}</code> with one more row and column of zeros. An eigenvalue with
   * a smaller eigenspace than its multiplicity keeps its vectors, and so do different eigenvalues
   * which are only close to each other compared with the norm of the matrix.
   */
  private static IAST independentEigenvectors(RealMatrix matrix, Complex[] values, IAST vectors) {
    final int n = matrix.getRowDimension();
    final int count = vectors.argSize();
    final double scale = matrix.getNorm1();
    if (count < 2 || !(scale > 0.0) || Double.isInfinite(scale)) {
      return vectors;
    }
    IASTMutable result = F.NIL;
    int start = 0;
    while (start < values.length) {
      int end = start + 1;
      while (end < values.length && values[end].getImaginary() == 0.0
          && values[start].getImaginary() == 0.0
          && isSameEigenvalue(values[start].getReal(), values[end].getReal(), n * scale)) {
        end++;
      }
      final int stop = Math.min(end, count);
      if (stop - start > 1 && isIllConditioned(vectors, start, stop, n)) {
        final RealMatrix shifted = matrix.copy();
        double mean = 0.0;
        for (int i = start; i < end; i++) {
          mean += values[i].getReal() / (end - start);
        }
        for (int i = 0; i < n; i++) {
          shifted.addToEntry(i, i, -mean);
        }
        final org.hipparchus.linear.SingularValueDecomposition svd =
            new org.hipparchus.linear.SingularValueDecomposition(shifted);
        final double[] singularValues = svd.getSingularValues();
        if (singularValues[n - (end - start)] <= n * EIGENSPACE_NOISE * scale) {
          final double[][] basis = new double[stop - start][];
          boolean accurate = true;
          for (int i = start; i < stop && accurate; i++) {
            basis[i - start] = svd.getV().getColumn(n - 1 - (i - start));
            // an eigenvalue which is 0 up to rounding errors is no measure for a row of zeros
            final double value = values[i].getReal();
            accurate = isEigenvector(matrix,
                isSameEigenvalue(value, 0.0, n * scale) ? 0.0 : value, basis[i - start],
                ((IAST) vectors.get(i + 1)).toDoubleVector());
          }
          if (accurate) {
            if (result.isNIL()) {
              result = vectors.copy();
            }
            for (int i = start; i < stop; i++) {
              result.set(i + 1, largestPositive(basis[i - start]));
            }
          }
        }
      }
      start = end;
    }
    return result.orElse(vectors);
  }

  /**
   * Whether two eigenvalues are one up to rounding errors: relative to their own size, or because
   * both are <code>0</code> compared with <code>scale</code>.
   */
  private static boolean isSameEigenvalue(double a, double b, double scale) {
    final double size = Math.max(Math.abs(a), Math.abs(b));
    return Math.abs(a - b) <= EIGENSPACE_NOISE * size || size <= ZERO_EIGENVALUE * scale;
  }

  /**
   * Whether the unit vector <code>candidate</code> is an eigenvector of <code>value</code> as good
   * as the one it replaces, up to the rounding errors of each row of the matrix. The norm of the
   * whole matrix is no measure: a row may be much smaller than another one.
   */
  private static boolean isEigenvector(RealMatrix matrix, double value, double[] candidate,
      double[] replaced) {
    final int n = candidate.length;
    final double[] residual = new double[n];
    final double[] rounding = new double[n];
    double replacedResidual = 0.0;
    for (int i = 0; i < n; i++) {
      double replacedSum = -value * replaced[i];
      double products = Math.abs(value * candidate[i]);
      double row = Math.abs(value);
      residual[i] = -value * candidate[i];
      for (int j = 0; j < n; j++) {
        final double entry = matrix.getEntry(i, j);
        residual[i] += entry * candidate[j];
        replacedSum += entry * replaced[j];
        products += Math.abs(entry * candidate[j]);
        row += Math.abs(entry);
      }
      rounding[i] = Math.max(EIGENVECTOR_RESIDUAL * products, 8.0 * n * Math.ulp(row));
      replacedResidual = Math.hypot(replacedResidual, replacedSum);
    }
    for (int i = 0; i < n; i++) {
      if (!(Math.abs(residual[i]) <= Math.max(replacedResidual, rounding[i]))) {
        return false;
      }
    }
    return true;
  }

  /** The relative size of the residual of an eigenvector which is rounding noise. */
  private static final double EIGENVECTOR_RESIDUAL = 1.0e-12;

  /**
   * Whether the unit vectors at the positions <code>start</code> (inclusive) to <code>stop</code>
   * (exclusive), counted from 0, are real and dependent, or nearly so.
   */
  private static boolean isIllConditioned(IAST vectors, int start, int stop, int n) {
    final double[][] rows = new double[stop - start][];
    for (int i = start; i < stop; i++) {
      final IExpr vector = vectors.get(i + 1);
      rows[i - start] = vector.isList() && ((IAST) vector).forAll(x -> x.isReal()) //
          ? ((IAST) vector).toDoubleVector()
          : null;
      if (rows[i - start] == null || rows[i - start].length != n) {
        return false;
      }
    }
    final double[] singularValues = new org.hipparchus.linear.SingularValueDecomposition(
        MatrixUtils.createRealMatrix(rows)).getSingularValues();
    return singularValues[singularValues.length - 1] < ILL_CONDITIONED_EIGENVECTORS;
  }

  /** The vector or its negative, so that the first component of the largest size is positive. */
  private static IAST largestPositive(double[] vector) {
    double largest = 0.0;
    for (double x : vector) {
      largest = Math.max(largest, Math.abs(x));
    }
    double sign = 1.0;
    for (double x : vector) {
      if (Math.abs(x) >= largest * (1.0 - EIGENVALUE_CLUSTER)) {
        sign = Math.signum(x);
        break;
      }
    }
    final double factor = sign;
    return F.mapRange(0, vector.length,
        i -> F.num(F.isZero(vector[i], EIGENVECTOR_CHOP) ? 0.0 : factor * vector[i]));
  }

  /**
   * The first <code>maxValues</code> (all for a negative number) eigenvalues, and if requested the
   * eigenvectors, of a real symmetric machine matrix from the symmetric decomposition, ordered as
   * the other decompositions order them. The Schur form behind the complex and the non-symmetric
   * decompositions doesn't converge for some symmetric matrices, for example the adjacency matrix
   * of a graph made of a few small components.
   *
   * @return <code>null</code> if the matrix isn't symmetric
   */
  private static IAST[] symmetricMachineEigensystem(RealMatrix matrix, int maxValues,
      boolean withVectors, EvalEngine engine) {
    final int n = matrix.getRowDimension();
    if (n != matrix.getColumnDimension()) {
      return null;
    }
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        if (matrix.getEntry(i, j) != matrix.getEntry(j, i)) {
          return null;
        }
      }
    }
    EigenDecompositionSymmetric eds = new EigenDecompositionSymmetric(matrix);
    double[] realValues = eds.getEigenvalues();
    Complex[] values = new Complex[realValues.length];
    for (int i = 0; i < values.length; i++) {
      values[i] = new Complex(realValues[i]);
    }
    int[] order = descendingNormOrder(values);
    IAST valueList = complexToList(reordered(values, order), maxValues);
    if (!withVectors) {
      return new IAST[] {valueList};
    }
    return new IAST[] {valueList, F.mapRange(0, valueList.argSize(),
        j -> S.Normalize.of(engine, Convert.vector2List(eds.getEigenvector(order[j]))))};
  }

  /** The entries of <code>matrix</code> as complex numbers. */
  private static Complex[][] complexEntries(RealMatrix matrix) {
    int rows = matrix.getRowDimension();
    int columns = matrix.getColumnDimension();
    Complex[][] entries = new Complex[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        entries[i][j] = new Complex(matrix.getEntry(i, j));
      }
    }
    return entries;
  }

  /**
   * The positions of the diagonal elements of a square triangular matrix in the order of the
   * eigenvalues: the eigenvalues of the matrix are exactly its diagonal elements, while the
   * decomposition splits a repeated eigenvalue by rounding.
   *
   * @return <code>null</code> if the matrix isn't triangular
   */
  private static int[] triangularDiagonalOrder(Complex[][] matrix) {
    int n = matrix.length;
    if (n == 0 || n != matrix[0].length || triangularShape(matrix) == 0) {
      return null;
    }
    Complex[] diagonal = new Complex[n];
    for (int i = 0; i < n; i++) {
      diagonal[i] = matrix[i][i];
    }
    return descendingNormOrder(diagonal);
  }

  private static Complex[] zeroVector(int n) {
    Complex[] vector = new Complex[n];
    Arrays.fill(vector, Complex.ZERO);
    return vector;
  }

  private static boolean isZero(Complex c) {
    return c.getReal() == 0.0 && c.getImaginary() == 0.0;
  }

  /**
   * <code>1</code> for an upper, <code>-1</code> for a lower triangular matrix (a diagonal matrix
   * is upper triangular), <code>0</code> otherwise.
   */
  private static int triangularShape(Complex[][] matrix) {
    int n = matrix.length;
    boolean upper = true;
    boolean lower = true;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        if (!isZero(matrix[i][j])) {
          upper &= j >= i;
          lower &= j <= i;
        }
      }
    }
    return upper ? 1 : lower ? -1 : 0;
  }

  /**
   * The eigensystem of a triangular machine matrix with the eigenvalues at the diagonal positions
   * <code>positions</code>. The eigenvector of the diagonal element at position <code>k</code> has
   * the component <code>1</code> at <code>k</code>, the components on the other side of the
   * diagonal <code>0</code>, and the rest by substitution. A substitution which divides a non-zero
   * value by <code>0</code> - a diagonal element equal to the eigenvalue - fails: the eigenvalue
   * is defective there, and the vector is a zero vector, placed after the vectors of the same
   * eigenvalue.
   *
   * @param real the matrix is real: the components are real numbers
   */
  private static IAST[] triangularEigensystem(Complex[][] matrix, int[] positions, int maxValues,
      boolean real) {
    int n = positions.length;
    boolean upper = triangularShape(matrix) > 0;
    Complex[][] vectors = new Complex[n][];
    for (int t = 0; t < n; t++) {
      int k = positions[t];
      Complex lambda = matrix[k][k];
      Complex[] x = zeroVector(n);
      x[k] = Complex.ONE;
      boolean defective = false;
      for (int step = 1; step < n && !defective; step++) {
        int i = upper ? k - step : k + step;
        if (i < 0 || i >= n) {
          break;
        }
        Complex sum = Complex.ZERO;
        for (int j = upper ? i + 1 : k; upper ? j <= k : j < i; j++) {
          sum = sum.add(matrix[i][j].multiply(x[j]));
        }
        Complex pivot = matrix[i][i].subtract(lambda);
        if (isZero(pivot)) {
          defective = !isZero(sum);
        } else {
          x[i] = sum.negate().divide(pivot);
        }
      }
      vectors[t] = defective ? null : normalizeComplexVector(x);
    }
    // the eigenvectors of each eigenvalue before its zero vectors
    int[] order = new int[n];
    int filled = 0;
    for (int t = 0; t < n; t++) {
      Complex lambda = matrix[positions[t]][positions[t]];
      if (t > 0 && isSameMachineNumber(lambda, matrix[positions[t - 1]][positions[t - 1]])) {
        continue;
      }
      for (int pass = 0; pass < 2; pass++) {
        for (int u = t; u < n
            && isSameMachineNumber(matrix[positions[u]][positions[u]], lambda); u++) {
          if ((vectors[u] != null) == (pass == 0)) {
            order[filled++] = u;
          }
        }
      }
    }
    int count = maxValues >= 0 && maxValues < n ? maxValues : n;
    Complex[] values = new Complex[count];
    IASTAppendable result = F.ListAlloc(count);
    for (int t = 0; t < count; t++) {
      values[t] = matrix[positions[order[t]]][positions[order[t]]];
      final Complex[] x = vectors[order[t]] == null ? zeroVector(n) : vectors[order[t]];
      result.append(real ? F.mapRange(0, n, j -> F.num(x[j].getReal()))
          : Convert.complexValues2List(x));
    }
    return new IAST[] {complexToList(values, -1), result};
  }

  /** The number of pairs of identical machine numbers in <code>values</code>. */
  private static int identicalPairs(Complex[] values) {
    int pairs = 0;
    for (int i = 0; i < values.length; i++) {
      for (int j = i + 1; j < values.length; j++) {
        if (isSameMachineNumber(values[i], values[j])) {
          pairs++;
        }
      }
    }
    return pairs;
  }

  /** The <code>values</code> in the order of the indices <code>order</code>. */
  private static Complex[] reordered(Complex[] values, int[] order) {
    Complex[] result = new Complex[order.length];
    for (int i = 0; i < order.length; i++) {
      result[i] = values[order[i]];
    }
    return result;
  }

  /**
   * A unit eigenvector whose distance from the span of the earlier eigenvectors of the same
   * eigenvalue is below this size depends on them.
   */
  private static final double DEPENDENT_EIGENVECTOR = 1.0e-7;

  /**
   * Whether two machine eigenvalues are the same number. Eigenvalues which differ keep an
   * eigenvector each, the ones of an iteration if they differ by more than its rounding error:
   * rounding splits a defective eigenvalue into nearly equal ones, and distinct eigenvalues of a
   * non-normal matrix may be as close. The option <code>ZeroTest</code> groups such eigenvalues.
   */
  private static boolean isSameMachineNumber(Complex a, Complex b) {
    return a.getReal() == b.getReal() && a.getImaginary() == b.getImaginary();
  }

  /**
   * The machine eigenvectors <code>vectors</code> of the eigenvalues <code>values</code>, with a
   * vector replaced by a zero vector where it depends on the earlier vectors of the same
   * eigenvalue: a defective eigenvalue has fewer independent eigenvectors than its multiplicity,
   * and the decomposition fills the missing ones with copies of the others.
   *
   * @param rounding the rounding error of the eigenvalues, up to which two of them are the same
   */
  private static IAST zeroDependentEigenvectors(IAST values, IAST vectors, double rounding) {
    final int count = Math.min(values.argSize(), vectors.argSize());
    Complex[] eigenvalues = new Complex[count];
    Complex[][] components = new Complex[count][];
    for (int i = 0; i < count; i++) {
      IExpr vector = vectors.get(i + 1);
      try {
        eigenvalues[i] = values.get(i + 1).evalfc();
        if (!vector.isList()) {
          return vectors;
        }
        IAST list = (IAST) vector;
        components[i] = new Complex[list.argSize()];
        for (int j = 0; j < list.argSize(); j++) {
          components[i][j] = list.get(j + 1).evalfc();
        }
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
        return vectors;
      }
    }
    IASTMutable result = vectors.copy();
    boolean[] zero = new boolean[count];
    for (int k = 1; k < count; k++) {
      List<Complex[]> basis = new ArrayList<Complex[]>();
      for (int i = 0; i < k; i++) {
        if (!zero[i] && components[i].length == components[k].length
            && eigenvalues[i].subtract(eigenvalues[k]).norm() <= rounding) {
          Complex[] u = components[i].clone();
          projectOut(u, basis);
          if (norm(u) > DEPENDENT_EIGENVECTOR) {
            basis.add(normalizeComplexVector(u));
          }
        }
      }
      if (basis.isEmpty()) {
        continue;
      }
      Complex[] rest = components[k].clone();
      final double length = norm(rest);
      projectOut(rest, basis);
      if (norm(rest) <= DEPENDENT_EIGENVECTOR * length) {
        zero[k] = true;
        result.set(k + 1, F.constantArray(F.CD0, components[k].length));
      }
    }
    return result;
  }

  /** A part of a component of a unit eigenvector below this size is rounding noise. */
  private static final double EIGENVECTOR_CHOP = 1.0e-14;

  /** Normalize <code>vector</code> to the Euclidean norm 1 in place. */
  private static Complex[] normalizeComplexVector(Complex[] vector) {
    final double norm = norm(vector);
    for (int i = 0; i < vector.length; i++) {
      vector[i] = vector[i].divide(norm);
    }
    return vector;
  }

  /**
   * Remove the components in the directions of the orthonormal vectors <code>basis</code> from
   * <code>vector</code>.
   */
  private static void projectOut(Complex[] vector, List<Complex[]> basis) {
    for (Complex[] u : basis) {
      Complex product = Complex.ZERO;
      for (int i = 0; i < vector.length; i++) {
        product = product.add(u[i].conjugate().multiply(vector[i]));
      }
      for (int i = 0; i < vector.length; i++) {
        vector[i] = vector[i].subtract(u[i].multiply(product));
      }
    }
  }

  /**
   * Inverse iteration, which keeps the iterated vector orthogonal to the vectors
   * <code>cluster</code> of the same eigenvalue.
   *
   * @param solver the solver of the matrix minus a shift near the eigenvalue
   * @param k determines the start vector, so that each eigenvalue gets its own one
   */
  private static Complex[] inverseIteration(FieldDecompositionSolver<Complex> solver, int n, int k,
      List<Complex[]> cluster) {
    Complex[] vector = new Complex[n];
    for (int i = 0; i < n; i++) {
      double t = (double) i * (k + 1);
      vector[i] = new Complex(1.0 + 0.5 * Math.sin(1.3 * t + 0.7), 0.5 * Math.cos(0.9 * t + 0.3));
    }
    projectOut(vector, cluster);
    normalizeComplexVector(vector);
    for (int iteration = 0; iteration < INVERSE_ITERATIONS; iteration++) {
      vector = solver.solve(MatrixUtils.createFieldVector(vector)).toArray();
      projectOut(vector, cluster);
      normalizeComplexVector(vector);
    }
    return vector;
  }

  /**
   * The eigenvectors of a complex machine matrix for the given eigenvalues. The vectors of a
   * repeated eigenvalue are orthogonal to each other, if the eigenvalue isn't defective. Each
   * vector has the norm 1 and its first component of the largest absolute value is real and
   * positive.
   */
  private static Complex[][] complexEigenvectors(FieldMatrix<Complex> matrix, Complex[] values) {
    final int n = values.length;
    double scale = 1.0;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        scale = Math.max(scale, matrix.getEntry(i, j).norm());
      }
    }
    Complex[][] vectors = new Complex[n][];
    for (int k = 0; k < n; k++) {
      List<Complex[]> cluster = new ArrayList<Complex[]>();
      for (int i = 0; i < k; i++) {
        if (values[i].subtract(values[k]).norm() <= EIGENVALUE_CLUSTER * scale) {
          cluster.add(vectors[i]);
        }
      }
      FieldMatrix<Complex> shifted = matrix.copy();
      Complex shift = values[k].add(scale * INVERSE_ITERATION_SHIFT).negate();
      for (int i = 0; i < n; i++) {
        shifted.addToEntry(i, i, shift);
      }
      FieldDecompositionSolver<Complex> solver =
          new FieldLUDecomposition<Complex>(shifted, c -> F.isZero(c), true).getSolver();
      Complex[] vector = inverseIteration(solver, n, k, cluster);
      if (!cluster.isEmpty()
          && residual(matrix.getData(), values[k], vector) > EIGENVALUE_CLUSTER * scale) {
        // a defective eigenvalue has too few independent eigenvectors
        vector = inverseIteration(solver, n, k, new ArrayList<Complex[]>());
      }
      vectors[k] = rotateLargestComponent(vector);
    }
    return vectors;
  }

  /** Multiply <code>vector</code> by a phase, which makes the largest component real positive. */
  private static Complex[] rotateLargestComponent(Complex[] vector) {
    double largest = 0.0;
    for (Complex c : vector) {
      largest = Math.max(largest, c.norm());
    }
    for (int k = 0; k < vector.length; k++) {
      final double norm = vector[k].norm();
      if (norm >= largest * (1.0 - EIGENVALUE_CLUSTER)) {
        final Complex phase = vector[k].conjugate().divide(norm);
        for (int i = 0; i < vector.length; i++) {
          vector[i] = i == k ? new Complex(norm) : vector[i].multiply(phase);
        }
        break;
      }
    }
    return vector;
  }

  /** The first <code>maxValues</code> (or all) of the eigenvectors as a list. */
  private static IAST complexEigenvectorList(FieldMatrix<Complex> matrix, Complex[] values,
      int maxValues) {
    final Complex[][] vectors = complexEigenvectors(matrix, values);
    return F.mapRange(0, maxValues >= 0 && maxValues < vectors.length ? maxValues : vectors.length,
        i -> Convert.complexValues2List(vectors[i]));
  }

  private static class Eigensystem extends AbstractEigenFunction {

    Eigensystem() {
      super("eigenvectors and eigenvalues");
    }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Eigensystem, arg1);
    }

    @Override
    protected IExpr select(IAST values, IAST vectors) {
      return F.List(values, vectors);
    }

    @Override
    protected IAST[] split(IExpr result) {
      return new IAST[] {(IAST) result.first(), (IAST) result.second()};
    }

    @Override
    protected @AllowNIL IExpr evaluateMatrix(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST1()) {
        IAST zero = zeroMatrixEigensystem(arg1);
        if (zero.isPresent()) {
          return zero;
        }
      }
      if (ToggleFeature.EIGENSYSTEM_SYMBOLIC) {
        if (!engine.isNumericMode() && !arg1.isNumericArgument(true)) {
          int maxValues = -1;
          if (ast.isAST2()) {
            maxValues = ast.arg2().toIntDefault(-1);
          }
          IAST temp = eigensystemSymbolic(ast, arg1, maxValues, false, engine);
          if (temp.isPresent()) {
            return temp;
          }
          return F.NIL;
        }
      }
      // switch to numeric calculation
      return numericEval(ast, engine);
      // CPD-OFF eigen functions share the matrix preamble
    }

    @Override
    public @AllowNIL IExpr matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker, IAST ast) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr matrixComplexEval(FieldMatrix<Complex> matrix, IAST ast) {
      int maxValues = eigenvalueCount(ast, EvalEngine.get());
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      IAST[] system = machineEigensystem(matrix, maxValues);
      return F.List(system[0], system[1]);
    }

    @Override
    public IAST realMatrixEval(RealMatrix matrix, EvalEngine engine, IAST ast) {
      int maxValues = eigenvalueCount(ast, engine);
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      // CPD-ON
      IAST[] system = machineEigensystem(matrix, maxValues, engine);
      return F.List(system[0], system[1]);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }

  /**
   *
   *
   * <pre>
   * Eigenvalues(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the numerical eigenvalues of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Eigenvalue">Wikipedia - Eigenvalue</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; Eigenvalues({{1,0,0},{0,1,0},{0,0,1}})
   * {1.0,1.0,1.0}
   * </pre>
   */
  private static class Eigenvalues extends AbstractEigenFunction {

    Eigenvalues() {
      super("eigenvalues");
    }

    @Override
    protected IExpr select(IAST values, IAST vectors) {
      return values;
    }

    @Override
    protected IAST[] split(IExpr result) {
      return new IAST[] {(IAST) result, null};
    }

    private static IAST pickValues(IAST eigenValuesList, final IExpr numberOfEigenvalues) {
      if (eigenValuesList.forAll(v -> v.isNumericFunction())) {
        if (numberOfEigenvalues != null && numberOfEigenvalues.isPresent()) {
          int n = numberOfEigenvalues.toIntDefault();
          if (F.isNotPresent(n)) {
            return F.NIL;
          }
          return takeEigenvalues(eigenValuesList, n);
        }
        return eigenValuesList;
      }
      return eigenValuesList;
    }

    /**
     * Select the first <code>n</code> eigenvalues, or the last <code>-n</code> eigenvalues if
     * <code>n</code> is negative.
     *
     * @param eigenValuesList the complete list of eigenvalues
     * @param n the number of eigenvalues to select
     * @return {@link F#NIL} if more eigenvalues are requested than the list contains
     */
    private static IAST takeEigenvalues(IAST eigenValuesList, int n) {
      if (n < 0) {
        if (eigenValuesList.argSize() < -n) {
          // Cannot take eigenvalues `1` through `2` out of the total of `3` eigenvalues.
          return Errors.printMessage(S.Eigenvalues, "takeeigen",
              F.List(F.C1, F.ZZ(n), F.ZZ(eigenValuesList.argSize())));
        }
        return eigenValuesList.subList(eigenValuesList.size() + n, eigenValuesList.size());
      }
      if (eigenValuesList.argSize() < n) {
        // Cannot take eigenvalues `1` through `2` out of the total of `3` eigenvalues.
        return Errors.printMessage(S.Eigenvalues, "takeeigen",
            F.List(F.C1, F.ZZ(n), F.ZZ(eigenValuesList.argSize())));
      }
      return eigenValuesList.subList(1, n + 1);
    }

    /**
     * The eigenvalues of a triangular matrix are its diagonal elements. Deriving them from the
     * characteristic polynomial produces huge unsimplified radicals instead, because the generic
     * solution formula can't recognize that the polynomial is already factored.
     *
     * <p>
     * Only used if at least one diagonal element isn't a number, because the eigenvalues of a
     * numeric matrix are returned sorted by decreasing absolute value.
     *
     * @param arg1 a square matrix
     * @param n the dimension of the square matrix
     * @return {@link F#NIL} if the matrix isn't an upper or lower triangular matrix, or if all
     *         diagonal elements are numbers
     */
    private static IAST triangularEigenvalues(IExpr arg1, int n) {
      if (!arg1.isList()) {
        return F.NIL;
      }
      final IAST matrix = (IAST) arg1;
      boolean symbolicDiagonal = false;
      boolean upperTriangular = true;
      boolean lowerTriangular = true;
      for (int i = 1; i <= n; i++) {
        IExpr rowExpr = matrix.get(i);
        if (!rowExpr.isList()) {
          return F.NIL;
        }
        IAST row = (IAST) rowExpr;
        for (int j = 1; j <= n; j++) {
          if (i == j) {
            if (!row.get(j).isNumber()) {
              symbolicDiagonal = true;
            }
          } else if (!row.get(j).isZero()) {
            if (j < i) {
              // an element below the diagonal
              upperTriangular = false;
            } else {
              lowerTriangular = false;
            }
            if (!upperTriangular && !lowerTriangular) {
              return F.NIL;
            }
          }
        }
      }
      if (!symbolicDiagonal) {
        return F.NIL;
      }
      return F.mapRange(1, n + 1, i -> ((IAST) matrix.get(i)).get(i));
    }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Eigenvalues, arg1);
    }

    @Override
    protected @AllowNIL IExpr evaluateMatrix(final IAST ast, EvalEngine engine) {
      IExpr numberOfEigenvalues = ast.argSize() > 1 ? ast.arg2() : F.NIL;
      int maxValues = eigenvalueCount(ast, engine);
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      if (ast.isAST1()) {
        IAST zero = zeroMatrixEigensystem(ast.arg1());
        if (zero.isPresent()) {
          return zero.arg1();
        }
      }
      if (!engine.isNumericMode()) {
        try {

          IExpr arg1 = ast.arg1();
          int[] dim = arg1.isMatrix(false);
          if (dim != null) {
            IAST eigenValues = F.NIL;
            if (dim[0] == 1 && dim[1] == 1) {
              // Eigenvalues({{a}})
              eigenValues = List(((IAST) arg1).getPart(1, 1));
            }
            if (eigenValues.isNIL()) {
              eigenValues = triangularEigenvalues(arg1, dim[0]);
              if (eigenValues.isPresent()) {
                // the diagonal in the order of the eigenvalues; eigensystemSymbolic() sorts its own
                eigenValues = numericEigenvaluesFirst(eigenValues, engine);
              }
            }
            if (eigenValues.isNIL() && ToggleFeature.EIGENSYSTEM_SYMBOLIC
                && !arg1.isNumericArgument(true)) {
              // request the complete list; takeEigenvalues() implements the selection for a
              // positive and a negative number of eigenvalues consistently
              IAST temp = eigensystemSymbolic(ast, arg1, -1, true, engine);
              if (temp.isList1() && temp.first().isList()) {
                eigenValues = (IAST) temp.first();
              }
            }
            if (eigenValues.isPresent()) {
              return numberOfEigenvalues.isPresent() ? takeEigenvalues(eigenValues, maxValues)
                  : eigenValues;
            }
          }

        } catch (final RuntimeException e) {
          return Errors.printMessage(ast.topHead(), e, engine);
        }
      }
      // switch to numeric calculation
      IExpr eigenValues = numericEval(ast, engine);
      if (eigenValues.isList()) {
        IAST sortFunction = pickValues((IASTMutable) eigenValues, numberOfEigenvalues);
        if (sortFunction.isPresent()) {
          return engine.evaluate(sortFunction);
        }
      }
      return F.NIL;
    }

    @Override
    public IExpr matrixComplexEval(FieldMatrix<Complex> matrix, IAST ast) {
      if (matrix.getRowDimension() <= MAX_CHECKED_EIGENSYSTEM) {
        return machineEigensystem(matrix, -1)[0];
      }
      Complex[][] entries = matrix.getData();
      int[] positions = triangularDiagonalOrder(entries);
      if (positions != null) {
        return triangularEigensystem(entries, positions, -1, false)[0];
      }
      Complex[] complexEigenvalues = sortedComplexEigenvalues(matrix);
      if (isHermitian(matrix)) {
        return complexToList(complexEigenvalues, -1);
      }
      return Convert.complexValues2List(complexEigenvalues);
    }

    /**
     * Test if the square <code>matrix</code> is equal to its conjugate transpose.
     */
    private static boolean isHermitian(FieldMatrix<Complex> matrix) {
      final int n = matrix.getRowDimension();
      if (n != matrix.getColumnDimension()) {
        return false;
      }
      for (int i = 0; i < n; i++) {
        for (int j = i; j < n; j++) {
          Complex a = matrix.getEntry(i, j);
          Complex b = matrix.getEntry(j, i);
          if (a.getReal() != b.getReal() || a.getImaginary() != -b.getImaginary()) {
            return false;
          }
        }
      }
      return true;
      // CPD-OFF eigen functions share the matrix preamble
    }

    @Override
    public @AllowNIL IExpr matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker, IAST ast) {
      return F.NIL;
    }

    @Override
    public IAST realMatrixEval(RealMatrix matrix, EvalEngine engine, IAST ast) {
      int maxValues = eigenvalueCount(ast, engine);
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      if (matrix.getRowDimension() <= MAX_CHECKED_EIGENSYSTEM) {
        // the same values as the ones of the eigenvectors
        return machineEigensystem(matrix, maxValues, engine)[0];
      }
      Complex[][] entries = complexEntries(matrix);
      int[] positions = triangularDiagonalOrder(entries);
      if (positions != null) {
        return triangularEigensystem(entries, positions, maxValues, true)[0];
      }
      try {
        // https://github.com/Hipparchus-Math/hipparchus/issues/337
        // CPD-ON
        // TODO https://github.com/Hipparchus-Math/hipparchus/issues/174
        ComplexEigenDecomposition ced = orderedEigenDecomposition(matrix);
        return complexToList(ced.getEigenvalues(), maxValues);
      } catch (RuntimeException rex) {
        Errors.rethrowsInterruptException(rex);
      }
      IAST[] symmetric = symmetricMachineEigensystem(matrix, maxValues, false, engine);
      if (symmetric != null) {
        return symmetric[0];
      }
      EigenDecompositionNonSymmetric edns = new EigenDecompositionNonSymmetric(matrix);
      int[] order = descendingNormOrder(edns.getEigenvalues());
      return complexToList(reordered(edns.getEigenvalues(), order), maxValues);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }

  /**
   * Eigenvectors(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * get the numerical eigenvectors of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Eigenvalue">Wikipedia - Eigenvalue</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; Eigenvectors({{1,0,0},{0,1,0},{0,0,1}})
   * {{1.0,0.0,0.0},{0.0,1.0,0.0},{0.0,0.0,1.0}}
   * </pre>
   */
  private static class Eigenvectors extends AbstractEigenFunction {

    Eigenvectors() {
      super("eigenvectors");
    }

    @Override
    protected IExpr select(IAST values, IAST vectors) {
      return vectors;
    }

    @Override
    protected IAST[] split(IExpr result) {
      return new IAST[] {null, (IAST) result};
    }

    // private static class OrderedComplexAbsEigenDecomposition extends ComplexEigenDecomposition {
    //
    // /**
    // * Constructor for the decomposition.
    // *
    // * @param matrix real matrix.
    // */
    // public OrderedComplexAbsEigenDecomposition(final RealMatrix matrix) {
    // this(
    // matrix,
    // ComplexEigenDecomposition.DEFAULT_EIGENVECTORS_EQUALITY,
    // ComplexEigenDecomposition.DEFAULT_EPSILON,
    // ComplexEigenDecomposition.DEFAULT_EPSILON_AV_VD_CHECK);
    // }
    //
    // /**
    // * Constructor for decomposition.
    // *
    // * <p>The {@code eigenVectorsEquality} threshold is used to ensure the L∞-normalized
    // * eigenvectors found using inverse iteration are different from each other. if
    // * \(min(|e_i-e_j|,|e_i+e_j|)\) is smaller than this threshold, the algorithm considers it has
    // * found again an already known vector, so it drops it and attempts a new inverse iteration
    // * with a different start vector. This value should be much larger than {@code epsilon} which
    // * is used for convergence
    // *
    // * @param matrix real matrix.
    // * @param eigenVectorsEquality threshold below which eigenvectors are considered equal
    // * @param epsilon Epsilon used for internal tests (e.g. is singular, eigenvalue ratio, etc.)
    // * @param epsilonAVVDCheck Epsilon criteria for final AV=VD check
    // * @since 1.9
    // */
    // public OrderedComplexAbsEigenDecomposition(
    // final RealMatrix matrix,
    // final double eigenVectorsEquality,
    // final double epsilon,
    // final double epsilonAVVDCheck) {
    // super(matrix, eigenVectorsEquality, epsilon, epsilonAVVDCheck);
    // final FieldMatrix<Complex> D = this.getD();
    // final FieldMatrix<Complex> V = this.getV();
    //
    // // getting eigen values
    // IndexedEigenvalue[] eigenValues = new IndexedEigenvalue[D.getRowDimension()];
    // for (int ij = 0; ij < matrix.getRowDimension(); ij++) {
    // eigenValues[ij] = new IndexedEigenvalue(ij, D.getEntry(ij, ij));
    // }
    //
    // // ordering
    // Arrays.sort(eigenValues);
    // for (int ij = 0; ij < matrix.getRowDimension() - 1; ij++) {
    // final IndexedEigenvalue eij = eigenValues[ij];
    //
    // if (ij == eij.index) {
    // continue;
    // }
    //
    // // exchanging D
    // final Complex previousValue = D.getEntry(ij, ij);
    // D.setEntry(ij, ij, eij.eigenValue);
    // D.setEntry(eij.index, eij.index, previousValue);
    //
    // // exchanging V
    // for (int k = 0; k < matrix.getRowDimension(); ++k) {
    // final Complex previous = V.getEntry(k, ij);
    // V.setEntry(k, ij, V.getEntry(k, eij.index));
    // V.setEntry(k, eij.index, previous);
    // }
    //
    // // exchanging eigenvalue
    // for (int k = ij + 1; k < matrix.getRowDimension(); ++k) {
    // if (eigenValues[k].index == ij) {
    // eigenValues[k].index = eij.index;
    // break;
    // }
    // }
    // }
    //
    // checkDefinition(matrix);
    // }
    //
    // /** {@inheritDoc} */
    // @Override
    // public FieldMatrix<Complex> getVT() {
    // return getV().transpose();
    // }
    //
    // /** Container for index and eigenvalue pair. */
    // private static class IndexedEigenvalue implements Comparable<IndexedEigenvalue> {
    //
    // /** Index in the diagonal matrix. */
    // private int index;
    //
    // /** Eigenvalue. */
    // private final Complex eigenValue;
    //
    // /**
    // * Build the container from its fields.
    // *
    // * @param index index in the diagonal matrix
    // * @param eigenvalue eigenvalue
    // */
    // IndexedEigenvalue(final int index, final Complex eigenvalue) {
    // this.index = index;
    // this.eigenValue = eigenvalue;
    // }
    //
    // /**
    // * {@inheritDoc}
    // *
    // * <p>Ordering uses real ordering as the primary sort order and imaginary ordering as the
    // * secondary sort order.
    // */
    // @Override
    // public int compareTo(final IndexedEigenvalue other) {
    // return Double.compare(other.eigenValue.abs().getReal(), eigenValue.abs().getReal());
    // }
    //
    // /** {@inheritDoc} */
    // @Override
    // public boolean equals(final Object other) {
    //
    // if (this == other) {
    // return true;
    // }
    //
    // if (other instanceof IndexedEigenvalue) {
    // final IndexedEigenvalue rhs = (IndexedEigenvalue) other;
    // return eigenValue.equals(rhs.eigenValue);
    // }
    //
    // return false;
    // }
    //
    // /**
    // * Get a hashCode for the pair.
    // *
    // * @return a hash code value for this object
    // */
    // @Override
    // public int hashCode() {
    // return 4563 + index + eigenValue.hashCode();
    // }
    // }
    // }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Eigenvectors, arg1);
    }

    @Override
    protected @AllowNIL IExpr evaluateMatrix(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IAST zero = zeroMatrixEigensystem(ast.arg1());
        if (zero.isPresent()) {
          return zero.arg2();
        }
      }
      if (ast.size() >= 2) {
        try {
          IExpr arg1 = ast.arg1();
          int[] dim = ast.arg1().isMatrix();
          if (dim != null) {
            if (dim[0] == 1 && dim[1] == 1) {
              // Eigenvectors({{a}}) - the single eigenvector is returned as a 1 x 1 matrix
              return F.list(F.list(C1));
            }
            if (ToggleFeature.EIGENSYSTEM_SYMBOLIC) {
              if (!engine.isNumericMode() && !arg1.isNumericArgument(true)) {
                int maxValues = eigenvalueCount(ast, engine);
                if (F.isNotPresent(maxValues)) {
                  return F.NIL;
                }
                IAST temp = eigensystemSymbolic(ast, arg1, maxValues, false, engine);
                if (temp.isList2()) {
                  return temp.second();
                }
              }
            }
          }
        } catch (final MathRuntimeException mre) {
          // org.hipparchus.exception.MathIllegalArgumentException: inconsistent dimensions: 0 != 3
          return Errors.printMessage(ast.topHead(), mre, engine);
        } catch (final ClassCastException | IndexOutOfBoundsException e) {
          return Errors.printMessage(ast.topHead(), e, engine);
        }
      }

      // switch to numeric calculation
      return numericEval(ast, engine);
    }

    @Override
    public @AllowNIL IExpr matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker, IAST ast) {
      return F.NIL;
    }

    @Override
    public @AllowNIL IExpr matrixComplexEval(FieldMatrix<Complex> matrix, IAST ast) {
      int maxValues = eigenvalueCount(ast, EvalEngine.get());
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      return machineEigensystem(matrix, maxValues)[1];
    }

    @Override
    public IAST realMatrixEval(RealMatrix matrix, EvalEngine engine, IAST ast) {
      int maxValues = eigenvalueCount(ast, engine);
      if (F.isNotPresent(maxValues)) {
        return F.NIL;
      }
      // TODO https://github.com/Hipparchus-Math/hipparchus/issues/174
      return machineEigensystem(matrix, maxValues, engine)[1];
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }

  /**
   * Matrix class that wraps a <code>FieldMatrix&lt;T&gt;</code> matrix, which is transformed to
   * reduced row echelon format.
   *
   * <p>
   * See: <a href="http://en.wikipedia.org/wiki/Row_echelon_form">Wikipedia - Row echelon form</a>.
   *
   * <p>
   * The code was adapted from:
   * <a href="http://rosettacode.org/wiki/Reduced_row_echelon_form#Java">Rosetta Code - Reduced row
   * echelon form</a>
   */
  /**
   * The exponents of the powers of two which bring the largest absolute entry of each column of a
   * matrix of machine numbers between <code>1/2</code> and <code>1</code> - see
   * {@link ColumnScaling}.
   */
  private static int[] columnExponents(RealMatrix matrix) {
    final int[] exponents = new int[matrix.getColumnDimension()];
    for (int j = 0; j < exponents.length; j++) {
      double max = 0.0;
      for (int i = 0; i < matrix.getRowDimension(); i++) {
        max = Math.max(max, Math.abs(matrix.getEntry(i, j)));
      }
      if (max > 0.0 && Double.isFinite(max)) {
        exponents[j] = Math.getExponent(max) + 1;
      }
    }
    return exponents;
  }

  /** The matrix with column <code>j</code> divided by <code>2^exponents[j]</code>. */
  private static RealMatrix scaleColumns(RealMatrix matrix, int[] exponents) {
    final RealMatrix scaled = matrix.copy();
    for (int j = 0; j < exponents.length; j++) {
      if (exponents[j] != 0) {
        for (int i = 0; i < scaled.getRowDimension(); i++) {
          scaled.setEntry(i, j, Math.scalb(scaled.getEntry(i, j), -exponents[j]));
        }
      }
    }
    return scaled;
  }

  /**
   * The columns of a matrix of inexact numbers, each multiplied by a power of the radix of the
   * numbers - 2 for machine numbers, 10 for numbers with more digits - so that its largest absolute
   * entry is between <code>1/radix</code> and <code>1</code>. The tests for zero of the matrix
   * functions have an absolute tolerance; for the scaled matrix it is a tolerance relative to each
   * column. So <code>10^-20</code> times a matrix has the rank of the matrix, and the determinant,
   * the inverse and the null space follow from the ones of the scaled matrix with the factors. A
   * power of the radix changes no digit of a number.
   */
  private static final class ColumnScaling {
    /** The factor of each column, <code>null</code> for a column which is not scaled. */
    private final IExpr[] factor;

    private final FieldMatrix<IExpr> scaled;

    private ColumnScaling(IExpr[] factor, FieldMatrix<IExpr> scaled) {
      this.factor = factor;
      this.scaled = scaled;
    }

    /**
     * @return <code>null</code> if a test for zero or a tolerance of the user is given - it is
     *         applied to the entries as they are -, an entry is no number, there is no inexact
     *         number, machine numbers are mixed with numbers of more digits, or no column needs a
     *         factor
     */
    static ColumnScaling of(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
      if (!(zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest
          || (zeroChecker instanceof AbstractMatrix1Expr.ToleranceTest
              && !((AbstractMatrix1Expr.ToleranceTest) zeroChecker).isGiven()))) {
        return null;
      }
      final int rows = matrix.getRowDimension();
      final int cols = matrix.getColumnDimension();
      boolean machine = false;
      boolean arbitrary = false;
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          final IExpr entry = matrix.getEntry(i, j);
          if (!entry.isNumber()) {
            return null;
          }
          if (entry.isDoubleNumber()) {
            machine = true;
          } else if (entry.isArbitraryPrecisionNumber()) {
            arbitrary = true;
          }
        }
      }
      if (machine == arbitrary) {
        return null;
      }
      final IExpr[] factor = new IExpr[cols];
      boolean scale = false;
      for (int j = 0; j < cols; j++) {
        if (machine) {
          double max = 0.0;
          for (int i = 0; i < rows; i++) {
            final INumber entry = (INumber) matrix.getEntry(i, j);
            max = Math.max(max, Math.hypot(entry.reDoubleValue(), entry.imDoubleValue()));
          }
          if (max > 0.0 && Double.isFinite(max)) {
            final int exponent = Math.getExponent(max) + 1;
            if (exponent != 0) {
              factor[j] = F.num(Math.scalb(1.0, -exponent));
              scale = true;
            }
          }
        } else {
          long max = Long.MIN_VALUE;
          for (int i = 0; i < rows; i++) {
            final IExpr entry = matrix.getEntry(i, j);
            if (!entry.isZero()) {
              max = Math.max(max, ((INumber) entry).apcomplexValue().scale());
            }
          }
          if (max != Long.MIN_VALUE && max != 0L) {
            factor[j] = F.Power(F.C10, F.ZZ(-max)).eval();
            scale = true;
          }
        }
      }
      if (!scale) {
        return null;
      }
      final FieldMatrix<IExpr> scaled = matrix.copy();
      for (int j = 0; j < cols; j++) {
        if (factor[j] != null) {
          for (int i = 0; i < rows; i++) {
            scaled.setEntry(i, j, scaled.getEntry(i, j).times(factor[j]));
          }
        }
      }
      return new ColumnScaling(factor, scaled);
    }

    FieldMatrix<IExpr> scaled() {
      return scaled;
    }

    /** The determinant of the matrix: the one of the scaled matrix divided by the factors. */
    IExpr determinant(IExpr scaledDeterminant) {
      IExpr result = scaledDeterminant;
      for (IExpr f : factor) {
        if (f != null) {
          result = result.divide(f);
        }
      }
      return result;
    }

    /**
     * The inverse of the matrix: row <code>j</code> of the inverse of the scaled matrix times the
     * factor of column <code>j</code>.
     */
    FieldMatrix<IExpr> inverse(FieldMatrix<IExpr> scaledInverse) {
      final FieldMatrix<IExpr> result = scaledInverse.copy();
      for (int j = 0; j < factor.length; j++) {
        if (factor[j] != null) {
          for (int k = 0; k < result.getColumnDimension(); k++) {
            result.setEntry(j, k, result.getEntry(j, k).times(factor[j]));
          }
        }
      }
      return result;
    }

    /**
     * The row reduced matrix of the matrix: a row of the scaled one, whose pivot is in column
     * <code>p</code>, with the entry in column <code>k</code> times the factor of <code>p</code>
     * divided by the one of <code>k</code>.
     */
    FieldMatrix<IExpr> rowReduced(FieldMatrix<IExpr> scaledReduced) {
      final FieldMatrix<IExpr> result = scaledReduced.copy();
      for (int i = 0; i < result.getRowDimension(); i++) {
        int pivot = -1;
        for (int k = 0; k < result.getColumnDimension(); k++) {
          if (!result.getEntry(i, k).isZero()) {
            pivot = k;
            break;
          }
        }
        if (pivot < 0) {
          continue;
        }
        for (int k = pivot + 1; k < result.getColumnDimension(); k++) {
          result.setEntry(i, k, ratio(result.getEntry(i, k), pivot, k));
        }
      }
      return result;
    }

    /**
     * A vector of the null space of the scaled matrix, whose free variable is column
     * <code>free</code>, as a vector of the null space of the matrix: entry <code>j</code> times
     * the factor of <code>j</code> divided by the one of <code>free</code>, so that the free
     * variable is 1 again.
     */
    void nullVector(FieldMatrix<IExpr> vectors, int row, int free) {
      for (int j = 0; j < vectors.getColumnDimension(); j++) {
        if (j != free) {
          vectors.setEntry(row, j, ratio(vectors.getEntry(row, j), j, free));
        }
      }
    }

    /**
     * <code>entry</code> times the factor of column <code>p</code> divided by the one of
     * <code>k</code>.
     */
    private IExpr ratio(IExpr entry, int p, int k) {
      if (entry.isZero()) {
        return entry;
      }
      IExpr result = entry;
      if (factor[p] != null) {
        result = result.times(factor[p]);
      }
      if (factor[k] != null) {
        result = result.divide(factor[k]);
      }
      return result;
    }
  }

  private static final class FieldReducedRowEchelonForm {
    /** Wrapper for a row and column index. */
    private static class RowColIndex {
      int row;
      int col;

      RowColIndex(int r, int c) {
        row = r;
        col = c;
      }

      @Override
      public String toString() {
        return "(" + row + ", " + col + ")";
      }
    }

    private final FieldMatrix<IExpr> originalMatrix;
    private FieldMatrix<IExpr> rowReducedMatrix;
    private FieldMatrix<IExpr> nullSpaceCache;
    private int matrixRankCache;

    /**
     * The columns of the pivots which the row reduction has used, row after row, or
     * <code>null</code> if they are read from the reduced matrix. Rounding leaves entries in the
     * reduced inexact matrix, which look like pivots.
     */
    private List<Integer> pivotColumns;

    /** Number of rows. */
    private final int numRows;

    /** Number of columns. */
    private final int numCols;

    private final Predicate<IExpr> zeroChecker;

    /** The columns of an inexact matrix, which is reduced scaled - or <code>null</code>. */
    private final ColumnScaling scaling;

    /** The row reduced matrix of the matrix itself, if it was reduced scaled. */
    private FieldMatrix<IExpr> unscaledCache;

    /**
     * Constructor which creates row reduced echelon matrix from the given <code>
     * FieldMatrix&lt;T&gt;</code> matrix.
     *
     * <p>
     * <b>Note:</b> use {@link AbstractMatrix1Expr#POSSIBLE_ZEROQ_TEST} as <code>zeroChecker
     * </code>,to trigger the simple &quot;numeric&quot; rowReduce method.
     *
     * @param matrix matrix which will be transformed to a row reduced echelon matrix.
     * @zeroChecker check if an element is 0.
     * @see #rowReduceAdvancedZeroTest()
     */
    public FieldReducedRowEchelonForm(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
      this.originalMatrix = matrix;
      this.zeroChecker = zeroChecker;
      this.numRows = matrix.getRowDimension();
      this.numCols = matrix.getColumnDimension();
      this.matrixRankCache = -1;
      this.nullSpaceCache = null;
      // the tests for zero have an absolute tolerance: an inexact matrix is reduced with columns
      // of the size 1, where the tolerance is relative to each column
      this.scaling = ColumnScaling.of(matrix, zeroChecker);
      final FieldMatrix<IExpr> reduced = scaling == null ? matrix : scaling.scaled();
      if (zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest) {
        FieldMatrix<IExpr> exact = FractionFreeElimination.rowReduce(reduced);
        if (exact != null) {
          this.rowReducedMatrix = exact;
          chopScaled();
          return;
        }
      }
      this.rowReducedMatrix = reduced.copy();
      if (zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest) {
        rowReduce();
      } else {
        rowReduceAdvancedZeroTest();
      }
      chopScaled();
    }

    /**
     * What the floating point arithmetic leaves of a zero is zero: the test is relative to the
     * column only while the columns are scaled.
     */
    private void chopScaled() {
      if (scaling == null) {
        return;
      }
      for (int i = 0; i < numRows; i++) {
        for (int j = 0; j < numCols; j++) {
          final IExpr entry = rowReducedMatrix.getEntry(i, j);
          if (!entry.isZero() && isZero(entry)) {
            rowReducedMatrix.setEntry(i, j, F.CD0);
          }
        }
      }
    }

    /** Whether the zero test is a function of the option <code>ZeroTest</code>. */
    private boolean hasGivenZeroTest() {
      return !(zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest
          || zeroChecker instanceof AbstractMatrix1Expr.ToleranceTest);
    }

    /** Whether the tolerance of the zero test is the one of the option <code>Tolerance</code>. */
    private boolean hasGivenTolerance() {
      return zeroChecker instanceof AbstractMatrix1Expr.ToleranceTest
          && ((AbstractMatrix1Expr.ToleranceTest) zeroChecker).isGiven();
    }

    /** Whether an entry of the matrix is a machine number. */
    private boolean isMachineMatrix() {
      for (int i = 0; i < numRows; i++) {
        for (int j = 0; j < numCols; j++) {
          if (originalMatrix.getEntry(i, j).isMachineNumber()) {
            return true;
          }
        }
      }
      return false;
    }

    /** Whether the matrix was reduced with scaled columns, and its zeros are set already. */
    public boolean isScaled() {
      return scaling != null;
    }

    /**
     * Set the inexact numbers in the column of <code>a</code> from the row of <code>a</code> on,
     * which the zero test finds zero, to zero: a number which no pivot can be is zero in the
     * result. A symbolic entry stays.
     */
    private void setZerosFromRow(RowColIndex a) {
      for (int i = a.row; i < numRows; i++) {
        IExpr entry = rowReducedMatrix.getEntry(i, a.col);
        if (entry.isInexactNumber() && !entry.isZero() && isZero(entry)) {
          rowReducedMatrix.setEntry(i, a.col, F.CD0);
        }
      }
    }

    /**
     * The pivot of the column <code>a.col</code> from the row <code>a.row</code> on: an entry which
     * is one or else the first one which isn't zero. For inexact numbers it is the one with the
     * largest absolute value, unless a zero test or a tolerance is given: that decides about the
     * entries in the order of the rows.
     *
     * @return <code>null</code> if all these entries are zero
     */
    private RowColIndex findPivot(RowColIndex a) {
      setZerosFromRow(a);
      int first = -1;
      int one = -1;
      int largest = -1;
      double largestSize = 0.0;
      boolean numbers = true;
      boolean inexact = false;
      for (int i = a.row; i < numRows; i++) {
        final IExpr entry = rowReducedMatrix.getEntry(i, a.col);
        if (isZero(entry)) {
          continue;
        }
        if (first < 0) {
          first = i;
        }
        if (one < 0 && isOne(entry)) {
          one = i;
        }
        numbers &= entry.isNumber();
        inexact |= entry.isInexactNumber();
        if (numbers) {
          final double size =
              Math.hypot(((INumber) entry).reDoubleValue(), ((INumber) entry).imDoubleValue());
          if (size > largestSize) {
            largestSize = size;
            largest = i;
          }
        }
      }
      if (first < 0) {
        return null;
      }
      if (numbers && inexact && largest >= 0 && !hasGivenZeroTest() && !hasGivenTolerance()) {
        return new RowColIndex(largest, a.col);
      }
      return new RowColIndex(one >= 0 ? one : first, a.col);
    }

    private IExpr getCoordinate(RowColIndex a) {
      return rowReducedMatrix.getEntry(a.row, a.col);
    }

    /**
     * Get the rank of the row reduced matrix.
     *
     * <p>
     * See: <a href="http://en.wikipedia.org/wiki/Rank_%28linear_algebra%29">Wikipedia - Rank
     * (linear algebra)</a>.
     *
     * @return the rank of the matrix.
     */
    public int getMatrixRank() {
      if (rowReducedMatrix.getRowDimension() == 0 || rowReducedMatrix.getColumnDimension() == 0) {
        return 0;
      }
      if (matrixRankCache < 0 && pivotColumns != null) {
        matrixRankCache = pivotColumns.size();
      }
      if (matrixRankCache < 0) {
        matrixRankCache = 0;
        int rows = rowReducedMatrix.getRowDimension() - 1;
        for (int i = rows; i >= 0; i--) {
          if (!isRowZeroes(i)) {
            matrixRankCache = i + 1;
            return matrixRankCache;
          }
        }
      }
      return matrixRankCache;
    }

    /**
     * Get the nullspace of the row reduced matrix.
     *
     * <p>
     * See: <a href="http://en.wikipedia.org/wiki/Kernel_%28linear_algebra%29">Wikipedia - Kernel
     * (linear algebra)</a>. <a href="http://en.wikibooks.org/wiki/Linear_Algebra/Null_Spaces">
     * Wikibooks - Null Spaces</a>.
     *
     * @param minusOneFactor factor <code>-1</code> for multiplying all elements of the free part of
     *        the reduced row echelon form matrix
     * @return <code>null</code> if the input matrix has full rank, otherwise return the nullspaace.
     */
    public FieldMatrix<IExpr> getNullSpace(IExpr minusOneFactor) {
      int rank = getMatrixRank();
      int newRowDimension = rowReducedMatrix.getColumnDimension() - rank;
      if (newRowDimension == 0) {
        return null;
      }
      int newColumnDimension = rowReducedMatrix.getColumnDimension();
      if (nullSpaceCache != null) {
        return nullSpaceCache;
      }
      nullSpaceCache = rowReducedMatrix.createMatrix(newRowDimension, newColumnDimension);
      getResultOfNullspace(minusOneFactor, rank);
      return nullSpaceCache;
    }

    private void getResultOfNullspace(IExpr minusOneFactor, int rank) {
      int numCols = nullSpaceCache.getColumnDimension();

      // Step 1: Find the pivot column for each non-zero row by scanning left-to-right
      int[] pivotCol = new int[rank];
      java.util.Arrays.fill(pivotCol, -1);
      for (int i = 0; i < rank; i++) {
        if (pivotColumns != null) {
          pivotCol[i] = pivotColumns.get(i);
          continue;
        }
        for (int k = 0; k < numCols; k++) {
          if (!isZero(rowReducedMatrix.getEntry(i, k))) {
            pivotCol[i] = k;
            break;
          }
        }
      }

      // Step 2: Mark which columns are pivot columns
      boolean[] isPivotCol = new boolean[numCols];
      for (int i = 0; i < rank; i++) {
        if (pivotCol[i] >= 0) {
          isPivotCol[pivotCol[i]] = true;
        }
      }

      // Step 3: For each free column, build one null space vector.
      // The null space vector for free column f has:
      // x_f = 1 (set after the -1 multiply)
      // x_{pivotCol[i]} = RREF[i][f] (to be negated by minusOneFactor)
      // The free columns are visited from right to left, because the basis vectors are ordered by
      // descending free variable.
      int row = 0;
      for (int freeCol = numCols - 1; freeCol >= 0; freeCol--) {
        if (!isPivotCol[freeCol]) {
          for (int i = 0; i < rank; i++) {
            if (pivotCol[i] >= 0) {
              nullSpaceCache.setEntry(row, pivotCol[i], rowReducedMatrix.getEntry(i, freeCol));
            }
          }
          row++;
        }
      }

      // Step 4: Multiply the pivot-column entries by minusOneFactor (typically -1)
      nullSpaceCache = nullSpaceCache.scalarMultiply(minusOneFactor);

      // Step 5: Set the free-variable positions to 1, a machine number for a machine matrix with
      // a given zero test
      final IExpr one = hasGivenZeroTest() && isMachineMatrix() ? F.CD1 : F.C1;
      row = 0;
      for (int freeCol = numCols - 1; freeCol >= 0; freeCol--) {
        if (!isPivotCol[freeCol]) {
          nullSpaceCache.setEntry(row, freeCol, one);
          if (scaling != null) {
            scaling.nullVector(nullSpaceCache, row, freeCol);
          }
          row++;
        }
      }
    }

    /**
     * Get the row reduced echelon form of the matrix.
     *
     * <p>
     * See: <a href="http://en.wikipedia.org/wiki/Row_echelon_form">Wikipedia - Row echelon
     * form</a>.
     *
     */
    public FieldMatrix<IExpr> getRowReducedMatrix() {
      if (scaling == null) {
        return rowReducedMatrix;
      }
      if (unscaledCache == null) {
        unscaledCache = scaling.rowReduced(rowReducedMatrix);
      }
      return unscaledCache;
    }

    /**
     * Test if <code>expr</code> equals the one element.
     *
     * @param expr
     * @return
     */
    final boolean isOne(IExpr expr) {
      return zeroChecker.test(F.C1.subtract(expr));
    }

    /**
     * Test if the <code>row</code> of the matrix contains only zero-elements.
     *
     * @param row
     * @return
     */
    private boolean isRowZeroes(int row) {
      IExpr[] temp = rowReducedMatrix.getRow(row);
      for (int i = 0; i < numCols; i++) {
        if (!isZero(temp[i])) {
          return false;
        }
      }

      return true;
    }

    /**
     * Test if <code>expr</code> equals the zero element.
     *
     * @param expr
     * @return
     */
    final boolean isZero(IExpr expr) {
      return zeroChecker.test(expr);
    }

    /**
     * Add the values of the row <code>to.row</code> to the product of the values of the row <code>
     * from.row * factor</code> and assign the result values back to the row <code>to.row</code>.
     *
     * @param to
     * @param from
     * @param factor
     */
    private void multiplyAdd(RowColIndex to, RowColIndex from, IExpr factor) {
      IExpr[] row = rowReducedMatrix.getRow(to.row);
      IExpr[] rowMultiplied = rowReducedMatrix.getRow(from.row);

      for (int i = 0; i < numCols; i++) {
        rowReducedMatrix.setEntry(to.row, i, row[i].plus((rowMultiplied[i].times(factor))));
      }
    }

    /**
     * Adds a row by the scalar of another row row2 = row2 + (row1 * scalar)
     *
     * @param rowIndex1 index of row to be added
     * @param rowIndex2 index or row that row1 is added to
     * @param scalar value to scale row by
     */
    private void rowAddScale(int rowIndex1, int rowIndex2, IExpr scalar) {
      if (!isZero(scalar)) {
        // number of columns in matrix
        int numColumns = rowReducedMatrix.getColumnDimension();

        for (int k = 0; k < numColumns; k++) {
          // matrix[rowIndex2][k] += (matrix[rowIndex1][k] * scalar);
          rowReducedMatrix.setEntry(rowIndex2, k, rowReducedMatrix.getEntry(rowIndex2, k)
              .plus(rowReducedMatrix.getEntry(rowIndex1, k).multiply(scalar)));
        }
      }
    }

    /**
     * Create the &quot;reduced row echelon form&quot; of a matrix.
     *
     * <p>
     * See: <a href="http://en.wikipedia.org/wiki/Row_echelon_form">Wikipedia - Row echelon
     * form</a>.
     *
     */
    private void rowReduce() {
      int pivotRow = 0;
      int i;

      // number of rows and columns in matrix
      int numRows = rowReducedMatrix.getRowDimension();
      int numColumns = rowReducedMatrix.getColumnDimension();
      final List<Integer> pivots = isInexactMatrix() ? new ArrayList<Integer>() : null;

      for (int k = 0; k < numRows; k++) {
        if (numColumns <= pivotRow) {
          break;
        }
        i = k;
        while (isZero(rowReducedMatrix.getEntry(i, pivotRow))) {
          i++;
          if (numRows == i) {
            i = k;
            pivotRow++;
            if (numColumns == pivotRow) {
              pivotRow--;
              break;
            }
          }
        }

        if (pivots != null) {
          final RowColIndex pivot = findPivot(new RowColIndex(k, pivotRow));
          if (pivot == null) {
            break;
          }
          i = pivot.row;
          pivots.add(pivotRow);
        }
        rowSwap(i, k);

        if (!isZero(rowReducedMatrix.getEntry(k, pivotRow))) {
          // Force pivot to be 1
          if (!isOne(rowReducedMatrix.getEntry(k, pivotRow))) {
            rowScale(k, (rowReducedMatrix.getEntry(k, pivotRow).inverse()));
          }
        }
        for (i = 0; i < numRows; i++) {
          if (i != k) {
            rowAddScale(k, i, rowReducedMatrix.getEntry(i, pivotRow).negate());
          }
        }
        pivotRow++;
      }
      pivotColumns = pivots;

      EvalEngine.get().addTraceStep(() -> Convert.matrix2List(originalMatrix),
          () -> Convert.matrix2List(rowReducedMatrix),
          F.list(S.RowReduce, F.$str("ReducedRowEchelonForm")));
    }

    /** Whether all the entries are numbers, at least one of them an inexact one. */
    private boolean isInexactMatrix() {
      boolean inexact = false;
      for (int i = 0; i < numRows; i++) {
        for (int j = 0; j < numCols; j++) {
          final IExpr entry = originalMatrix.getEntry(i, j);
          if (!entry.isNumber()) {
            return false;
          }
          inexact |= entry.isInexactNumber();
        }
      }
      return inexact;
    }

    /**
     * Create the &quot;reduced row echelon form&quot; of a matrix with an advanced symbolic
     * ZeroTest
     *
     * <p>
     * See: <a href="http://en.wikipedia.org/wiki/Row_echelon_form">Wikipedia - Row echelon
     * form</a>.
     *
     */
    private void rowReduceAdvancedZeroTest() {
      int row = 0;
      for (int col = 0; col < numCols && row < numRows; col++) {
        EvalEngine.get().checkTimeLimit();
        final RowColIndex top = new RowColIndex(row, col);
        final RowColIndex pivot = findPivot(top);
        if (pivot == null) {
          // a free column
          continue;
        }
        if (pivot.row != row) {
          rowSwap(pivot.row, row);
        }
        if (!getCoordinate(top).isOne()) {
          scaleRow(top, getCoordinate(top).inverse());
        }
        // create zeros below and above the pivot
        for (int i = 0; i < numRows; i++) {
          if (i != row) {
            final RowColIndex other = new RowColIndex(i, col);
            // the pivot is one, up to rounding - or an inexact zero if its last digits were lost
            final IExpr unit = getCoordinate(top);
            final IExpr factor = getCoordinate(other).negate();
            multiplyAdd(other, top,
                unit.isInexactNumber() && unit.isZero() ? factor : factor.divide(unit));
            // a rounding error left here would grow with the scale factor of a small pivot, and
            // look like the first entry of the row
            final IExpr eliminated = getCoordinate(other);
            if (eliminated.isInexactNumber() && !eliminated.isZero()) {
              rowReducedMatrix.setEntry(i, col, F.CD0);
            }
          }
        }
        row++;
      }
      EvalEngine.get().addTraceStep(() -> Convert.matrix2List(originalMatrix),
          () -> Convert.matrix2List(rowReducedMatrix),
          F.list(S.RowReduce, F.$str("ReducedRowEchelonForm")));
    }

    /**
     * Multiplies a row by a scalar.
     *
     * @param rowIndex index of row to be scaled
     * @param scalar value to scale row by
     */
    private void rowScale(int rowIndex, IExpr scalar) {
      if (!isZero(scalar)) {
        // number of columns in matrix
        int numColumns = rowReducedMatrix.getColumnDimension();

        for (int k = 0; k < numColumns; k++) {
          rowReducedMatrix.setEntry(rowIndex, k,
              rowReducedMatrix.getEntry(rowIndex, k).multiply(scalar));
        }
      }
    }

    /**
     * Swap positions of 2 rows
     *
     * @param rowIndex1 first index of row to swap
     * @param rowIndex2 second index of row to swap
     */
    private void rowSwap(int rowIndex1, int rowIndex2) {
      if (rowIndex1 != rowIndex2) {
        // number of columns in matrix
        final int numColumns = rowReducedMatrix.getColumnDimension();

        for (int k = 0; k < numColumns; k++) {
          IExpr hold = rowReducedMatrix.getEntry(rowIndex2, k);
          rowReducedMatrix.setEntry(rowIndex2, k, rowReducedMatrix.getEntry(rowIndex1, k));
          rowReducedMatrix.setEntry(rowIndex1, k, hold);
        }
      }
    }

    /**
     * Multiply all <code>x.row</code> elements with the scalar <code>factor</code>.
     *
     * @param x
     * @param factor
     */
    private void scaleRow(RowColIndex x, IExpr factor) {
      for (int i = 0; i < numCols; i++) {
        rowReducedMatrix.multiplyEntry(x.row, i, factor);
      }
    }
  }

  private static class FourierMatrix extends AbstractFunctionEvaluator {

    /**
     * Complex number on unit circle with given argument.
     *
     * @param arg
     * @return complex number on unit circle with given argument
     */
    private static IExpr unit(IExpr arg) {
      return F.Plus(F.Cos(arg), F.Times(F.CI, F.Sin(arg)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final int m = arg1.toMachineInt();
      if (m <= 0) {
        if (arg1.isNumber()) {
          // Positive integer (less equal 2147483647) expected at position `2` in `1`.
          return Errors.printPositionMessage(S.FourierMatrix, "intpm", ast, 1, engine);
        }
        return F.NIL;
      }
      IAST scalar = F.Sqrt(F.QQ(1, m));
      return F.matrix((i, j) -> unit(F.QQ(2L * (i) * (j), m).times(S.Pi)).times(scalar), m, m);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * FromPolarCoordinates({r, t})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the cartesian coordinates for the polar coordinates <code>{r, t}</code>.
   *
   * </blockquote>
   *
   * <pre>
   * FromPolarCoordinates({r, t, p})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the cartesian coordinates for the polar coordinates <code>{r, t, p}</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FromPolarCoordinates({r, t})
   * {r*Cos(t),r*Sin(t)}
   *
   * &gt;&gt; FromPolarCoordinates({r, t, p})
   * {r*Cos(t),r*Cos(p)*Sin(t),r*Sin(p)*Sin(t)}
   * </pre>
   */
  public static class FromPolarCoordinates extends AbstractCoordinateConversion {

    @Override
    protected @AllowNIL IExpr convert(IAST vector, final IAST ast, EvalEngine engine) {
      if (vector.argSize() == 2) {
        return fromPolarCoordinates2(vector.arg1(), vector.arg2(), ast, engine);
      } else if (vector.argSize() == 3) {
        return fromPolarCoordinates3(vector.arg1(), vector.arg2(), vector.arg3(), ast, engine);
      }
      return F.NIL;
    }

    private IExpr fromPolarCoordinates2(IExpr r, IExpr theta, final IAST ast, EvalEngine engine) {
      if (r.lessEqualThan(F.C0).isTrue() //
          || (theta.greaterThan(S.Pi).isTrue() || theta.lessEqualThan(F.CNPi).isTrue())) {
        return badPointMessage(ast, engine);
      }
      return F.list(F.Times(r, F.Cos(theta)), F.Times(r, F.Sin(theta)));
    }

    private IExpr fromPolarCoordinates3(IExpr r, IExpr theta, IExpr phi, final IAST ast,
        EvalEngine engine) {
      if (isBadSphericalPoint(r, theta, phi)) {
        return badPointMessage(ast, engine);
      }
      return F.list(F.Times(r, F.Cos(theta)), F.Times(r, F.Cos(phi), F.Sin(theta)),
          F.Times(r, F.Sin(theta), F.Sin(phi)));
    }
  }


  /**
   * The coordinate conversions: a vector is converted, a list which is no vector is threaded over.
   */
  private abstract static class AbstractCoordinateConversion extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      if (arg1.isVector() > 0) {
        return convert(denseVector(arg1), ast, engine);
      }
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        return list.mapThreadEvaled(engine, F.ListAlloc(list.size()), ast, 1);
      }
      return F.NIL;
    }

    /**
     * Convert the coordinates <code>vector</code>.
     *
     * @return {@link F#NIL} if the number of coordinates isn't supported
     */
    protected abstract IExpr convert(IAST vector, final IAST ast, EvalEngine engine);

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    /**
     * The entries of a vector as an {@link IAST}: the vector itself if it is an AST, otherwise (for
     * example a sparse array) a list of its entries.
     *
     * @param vector an expression for which {@link IExpr#isVector()} is positive
     */
    private static IAST denseVector(IExpr vector) {
      if (vector.isAST()) {
        return (IAST) vector;
      }
      return Convert.vector2List(Convert.list2Vector(vector));
    }
  }

  /**
   * Print the message that the evaluation point <code>ast.arg1()</code> is not a valid set of polar
   * or hyperspherical coordinates.
   *
   * @return <code>F.NIL</code>
   */
  private static IExpr badPointMessage(final IAST ast, EvalEngine engine) {
    // Evaluation point `1` is not a valid set of polar or hyperspherical coordinates.
    return Errors.printMessage(ast.topHead(), "bdpt", F.List(ast.arg1()), engine);
  }

  /**
   * Test if <code>{r, theta, phi}</code> is outside the range <code>r &gt; 0</code>,
   * <code>0 &lt; theta &lt; Pi</code>, <code>-Pi &lt; phi &lt;= Pi</code> of spherical coordinates.
   */
  private static boolean isBadSphericalPoint(IExpr r, IExpr theta, IExpr phi) {
    return r.lessEqualThan(F.C0).isTrue() //
        || (theta.greaterEqualThan(S.Pi).isTrue() || theta.lessEqualThan(F.C0).isTrue()) //
        || (phi.greaterThan(S.Pi).isTrue() || phi.lessEqualThan(F.CNPi).isTrue());
  }

  public static class FromSphericalCoordinates extends AbstractCoordinateConversion {

    @Override
    protected @AllowNIL IExpr convert(IAST vector, final IAST ast, EvalEngine engine) {
      if (vector.argSize() == 3) {
        return fromSphericalCoordinates(vector.arg1(), vector.arg2(), vector.arg3(), ast, engine);
      }
      return F.NIL;
    }

    private IExpr fromSphericalCoordinates(IExpr r, IExpr theta, IExpr phi, final IAST ast,
        EvalEngine engine) {
      if (isBadSphericalPoint(r, theta, phi)) {
        return badPointMessage(ast, engine);
      }
      return F.list(F.Times(r, F.Sin(theta), F.Cos(phi)), //
          F.Times(r, F.Sin(theta), F.Sin(phi)), //
          F.Times(r, F.Cos(theta)));
    }
  }


  /**
   *
   *
   * <pre>
   * HadamardMatrix(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the order <code>n</code> Hadamard matrix, normalized so that its entries are
   * <code>1/Sqrt(n)</code> and <code>-1/Sqrt(n)</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; HadamardMatrix(4)
   * {{1/2,1/2,1/2,1/2},
   *  {1/2,1/2,-1/2,-1/2},
   *  {1/2,-1/2,-1/2,1/2},
   *  {1/2,-1/2,1/2,-1/2}}
   * </pre>
   */
  private static class HadamardMatrix extends AbstractFunctionOptionEvaluator {

    /** {@link S#Method} <code>"Sequency"</code> - Walsh ordering; the default. */
    private static final int SEQUENCY = 0;

    /** {@link S#Method} <code>"BitComplement"</code> - Sylvester (natural) ordering. */
    private static final int BIT_COMPLEMENT = 1;

    /** {@link S#Method} <code>"GrayCode"</code> - dyadic (Paley) ordering. */
    private static final int GRAY_CODE = 2;

    /** {@link S#TargetStructure} <code>"Dense"</code>; the default. */
    private static final int DENSE = 0;

    /** {@link S#TargetStructure} <code>"Sparse"</code>. */
    private static final int SPARSE = 1;

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      IExpr arg1 = ast.arg1();
      int order = arg1.toIntDefault();
      if (order <= 0) {
        if (arg1.isNumber()) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.HadamardMatrix, "intpm", ast, 1, engine);
        }
        return F.NIL;
      }
      if (Integer.bitCount(order) != 1) {
        // The order `1` in `2` is restricted to a power of 2.
        return Errors.printMessage(S.HadamardMatrix, "hdmpow2", F.list(arg1, ast), engine);
      }

      final int method = methodValue(options[0]);
      if (method < 0) {
        return unsupportedOption(S.Method, options[0], engine);
      }
      IExpr scale = scaleFactor(order, options[1], engine);
      if (!scale.isPresent()) {
        return unsupportedOption(S.WorkingPrecision, options[1], engine);
      }
      int structure = targetStructureValue(options[2]);
      if (structure < 0) {
        return unsupportedOption(S.TargetStructure, options[2], engine);
      }

      final IExpr plus = scale;
      final IExpr minus = engine.evaluate(scale.negate());
      final int bits = Integer.numberOfTrailingZeros(order);
      if (structure == SPARSE) {
        return F.sparseMatrix((i, j) -> entry(method, bits, i, j, plus, minus), order, order);
      }
      return F.matrix((i, j) -> entry(method, bits, i, j, plus, minus), order, order);
    }

    /**
     * The <code>(row, column)</code> entry of the normalized Hadamard matrix.
     *
     * @param method one of {@link #SEQUENCY}, {@link #BIT_COMPLEMENT}, {@link #GRAY_CODE}
     * @param bits the number of index bits, i.e. <code>Log2(order)</code>
     * @param plus the matrix entry <code>1/Sqrt(order)</code>
     * @param minus the matrix entry <code>-1/Sqrt(order)</code>
     */
    private static IExpr entry(int method, int bits, int row, int column, IExpr plus, IExpr minus) {
      return (Integer.bitCount(rowIndex(method, bits, row) & column) & 1) == 0 ? plus : minus;
    }

    /**
     * Map a row of the requested ordering onto the row of the natural (Sylvester) Hadamard matrix
     * it is built from.
     */
    private static int rowIndex(int method, int bits, int row) {
      switch (method) {
        case BIT_COMPLEMENT:
          return row;
        case GRAY_CODE:
          return bitReverse(row, bits);
        default:
          // "Sequency" - the rows are ordered by an increasing number of sign changes
          return bitReverse(row ^ (row >>> 1), bits);
      }
    }

    /** Reverse the lowest <code>bits</code> bits of <code>value</code>. */
    private static int bitReverse(int value, int bits) {
      return bits == 0 ? 0 : Integer.reverse(value) >>> (32 - bits);
    }

    private static int methodValue(IExpr method) {
      if (method == S.Automatic) {
        return SEQUENCY;
      }
      if (method.isString()) {
        String str = method.toString();
        if ("Sequency".equals(str)) {
          return SEQUENCY;
        }
        if ("BitComplement".equals(str)) {
          return BIT_COMPLEMENT;
        }
        if ("GrayCode".equals(str)) {
          return GRAY_CODE;
        }
      }
      return -1;
    }

    private static int targetStructureValue(IExpr targetStructure) {
      if (targetStructure == S.Automatic) {
        return DENSE;
      }
      if (targetStructure.isString()) {
        String str = targetStructure.toString();
        if ("Dense".equals(str)) {
          return DENSE;
        }
        if ("Sparse".equals(str)) {
          return SPARSE;
        }
      }
      return -1;
    }

    /**
     * <code>1/Sqrt(order)</code> in the precision requested by the {@link S#WorkingPrecision}
     * option.
     *
     * @return {@link F#NIL} if the option value isn't supported
     */
    private static @AllowNIL IExpr scaleFactor(int order, IExpr workingPrecision, EvalEngine engine) {
      IExpr exact = engine.evaluate(F.Power(F.ZZ(order), F.CN1D2));
      if (workingPrecision.isInfinity() || workingPrecision == S.Automatic) {
        return exact;
      }
      if (workingPrecision == S.MachinePrecision) {
        return F.num(1.0 / Math.sqrt(order));
      }
      int precision = workingPrecision.toIntDefault();
      if (precision > 0) {
        return S.N.of(engine, exact, F.ZZ(precision));
      }
      return F.NIL;
    }

    private static IExpr unsupportedOption(IBuiltInSymbol option, IExpr value, EvalEngine engine) {
      // `1` currently not supported in `2`.
      return Errors.printMessage(S.HadamardMatrix, "unsupported",
          F.list(F.Rule(option, value), S.HadamardMatrix), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, //
          new IBuiltInSymbol[] {S.Method, S.WorkingPrecision, S.TargetStructure}, //
          new IExpr[] {S.Automatic, F.CInfinity, S.Automatic});
    }

    /** The structured <code>TargetStructure</code> values aren't supported. */
    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  private static class HankelMatrix extends AbstractMatrixGenerator {

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      final int length1 = arg1.isVector();
      if (length1 >= 0) {
        final IAST vector1;
        if (length1 == 0) {
          // Argument `1` at position `2` is not a non-empty vector.
          return Errors.printMessage(S.HankelMatrix, "vector", F.List(arg1, F.C1), engine);
        }
        IExpr normal = arg1.normal(false);
        if (normal.isAST()) {
          vector1 = (IAST) normal;
          if (vector1.isPresent()) {
            if (ast.isAST1()) {
              return F.matrix((i, j) -> (i + j + 1) <= length1 ? vector1.get(i + j + 1) : F.C0,
                  length1, length1);
            }
            if (ast.isAST2()) {
              IExpr arg2 = ast.arg2();
              int length2 = arg2.isVector();
              if (length2 < 0) {
                // Argument `1` at position `2` is not a non-empty vector.
                return Errors.printMessage(S.HankelMatrix, "vector", F.List(arg2, F.C2), engine);
              }
              final IAST vector2;
              IExpr normal2 = arg2.normal(false);
              if (normal.isAST()) {
                vector2 = (IAST) normal2;
                if (vector2.isPresent()) {
                  if (length2 > 0 && !vector1.get(length1).equals(vector2.get(1))) {
                    // Warning: the column element `1` and row element `2` at positions `3` and
                    // `4`
                    // are
                    // not the same. Using column element.
                    Errors.printMessage(S.HankelMatrix, "crs",
                        F.List(vector1.get(length1), vector2.get(1), F.ZZ(length1), F.C1), engine);
                  }
                  return F.matrix((i, j) -> (i + j + 1) <= length1 ? vector1.get(i + j + 1)
                      : vector2.get(i + j + 2 - length1), length1, length2);
                }
              }
            }
          }
        }
      } else {
        if (ast.isAST1()) {
          int n = arg1.toMachineInt();
          if (n > 0) {
            return F.matrix((i, j) -> (i + j + 1) <= n ? F.ZZ(i + j + 1) : F.C0, n, n);
          }
          if (n != Integer.MAX_VALUE) {
            // Positive machine-sized integer expected at position `2` in `1`.
            return Errors.printPositionMessage(S.HankelMatrix, "intpm", ast, 1, engine);
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  private static class HessenbergDecomposition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      RealMatrix matrix;
      boolean togetherMode = engine.isTogetherMode();
      try {
        engine.setTogetherMode(true);
        final IExpr arg1 = ast.arg1();
        int[] dim = arg1.isMatrix();
        if (dim != null && dim[0] > 0 && dim[1] > 0) {
          if (dim[0] != dim[1]) {
            // Argument `1` at position `2` is not a non-empty square matrix.
            return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
          }
          // arbitrary-precision numbers keep their precision
          IAST precise = decomposeArbitraryPrecision(arg1);
          if (precise.isPresent()) {
            return precise;
          }
          matrix = arg1.toRealMatrix();
          if (matrix != null) {
            if (rejectsExactMatrix() && arg1.isFree(x -> x.isInexactNumber(), false)) {
              // the decomposition is only computed in machine precision
              // `1` has received a matrix with infinite precision.
              return Errors.printMessage(ast.topHead(), "schurf", F.list(ast.topHead()), engine);
            }
            RealMatrix[] pt = decompose(matrix);
            IASTAppendable m1 = Convert.matrix2List(pt[0]);
            if (m1.isPresent()) {
              IASTAppendable m2 = Convert.matrix2List(pt[1]);
              if (m2.isPresent()) {
                return F.list(m1, m2);
              }
            }
          } else if (arg1.isList() && ((IAST) arg1)
              .forAll(row -> ((IAST) row).forAll(x -> x.isNumericFunction(true)))) {
            if (arg1.isFree(x -> x.isInexactNumber(), false)) {
              // `1` has received a matrix with infinite precision.
              return Errors.printMessage(ast.topHead(), "schurf", F.list(ast.topHead()), engine);
            }
            FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(arg1);
            if (complexMatrix != null) {
              FieldMatrix<Complex>[] pt = decompose(complexMatrix);
              IASTAppendable m1 = Convert.complexMatrix2List(pt[0]);
              if (m1.isPresent()) {
                IASTAppendable m2 = Convert.complexMatrix2List(pt[1]);
                if (m2.isPresent()) {
                  return F.list(m1, m2);
                }
              }
            }
          } else if (arg1.isList()) {
            // `1` has received a matrix with non-numeric elements.
            return Errors.printMessage(ast.topHead(), "schurn", F.list(ast.topHead()), engine);
          }
        }
      } catch (IndexOutOfBoundsException | ClassCastException | MathRuntimeException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }

      return F.NIL;
    }

    /**
     * Whether a matrix without inexact entries is rejected with the <code>schurf</code> message.
     */
    protected boolean rejectsExactMatrix() {
      return true;
    }

    /**
     * The decomposition of a square matrix of arbitrary-precision numbers in the least precision of
     * its entries.
     *
     * @return {@link F#NIL} if the matrix has no arbitrary-precision number, a machine number or an
     *         entry which isn't a number
     */
    protected @AllowNIL IAST decomposeArbitraryPrecision(IExpr matrix) {
      return ApfloatMatrices.hessenbergDecomposition(matrix);
    }

    /** The matrices <code>{p, h}</code> of the Hessenberg decomposition of <code>matrix</code>. */
    protected RealMatrix[] decompose(RealMatrix matrix) {
      HessenbergTransformer hessenbergTransformer = new HessenbergTransformer(matrix);
      return new RealMatrix[] {hessenbergTransformer.getP(), hessenbergTransformer.getH()};
    }

    /** The decomposition of the complex machine matrix <code>matrix</code>. */
    protected FieldMatrix<Complex>[] decompose(FieldMatrix<Complex> matrix) {
      return ApfloatMatrices.machineComplexHessenberg(matrix);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * HilbertMatrix(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the hilbert matrix with <code>n</code> rows and columns.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Hilbert_matrix">Wikipedia - Hilbert matrix</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; HilbertMatrix(2)
   * {{1,1/2},
   *  {1/2,1/3}}
   * </pre>
   */
  private static class HilbertMatrix extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] dimension = LinearAlgebraUtil.dimensionMatrix(ast.arg1(), engine);
      if (dimension == null) {
        // Positive integer (less equal 2147483647) expected at position `2` in `1`.
        return Errors.printPositionMessage(S.HilbertMatrix, "intpm", ast, 1, engine);
      }
      return F.matrix((i, j) -> F.QQ(1, i + j + 1), dimension[0], dimension[1]);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }


  /**
   *
   *
   * <pre>
   * IdentityMatrix(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the identity matrix with <code>n</code> rows and columns.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; IdentityMatrix(3)
   * {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}}
   * </pre>
   */
  private static class IdentityMatrix extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] dimension = LinearAlgebraUtil.dimensionMatrix(ast.arg1(), engine);
      if (dimension == null) {
        // Positive integer (less equal 2147483647) expected at position `2` in `1`.
        return Errors.printPositionMessage(S.IdentityMatrix, "intpm", ast, 1, engine);
      }
      if (ast.isAST2()) {
        IExpr structure = ast.arg2();
        if (structure.isRuleAST() && structure.first() == S.TargetStructure) {
          // TargetStructure -> "Dense" or "Sparse"
          IExpr value = structure.second();
          if (value.isString("Dense")) {
            structure = S.List;
          } else if (value.isString("Sparse")) {
            structure = S.SparseArray;
          } else {
            return F.NIL;
          }
        }
        if (structure == S.SparseArray) {
          return SparseArrayExpr.diagonalMatrix(i -> F.C1, Math.min(dimension[0], dimension[1]), 0,
              dimension[0], dimension[1]);
        }
        if (structure != S.List) {
          // Argument `1` at position `2` is not List or SparseArray.
          return Errors.printMessage(S.IdentityMatrix, "targ", F.list(ast, F.C1), engine);
        }
      }
      return F.matrix((i, j) -> i == j ? F.C1 : F.C0, dimension[0], dimension[1]);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Adjugate.setEvaluator(new Adjugate());
      S.ArrayDepth.setEvaluator(new ArrayDepth());
      S.ArrayFlatten.setEvaluator(new ArrayFlatten());
      S.CharacteristicPolynomial.setEvaluator(new CharacteristicPolynomial());
      S.CholeskyDecomposition.setEvaluator(new CholeskyDecomposition());
      S.CompanionMatrix.setEvaluator(new CompanionMatrix());
      S.ConjugateTranspose.setEvaluator(new ConjugateTranspose());
      S.Cofactor.setEvaluator(new Cofactor());
      S.Cross.setEvaluator(new Cross());
      S.DesignMatrix.setEvaluator(new DesignMatrix());
      S.Det.setEvaluator(new Det());
      S.Diagonal.setEvaluator(new Diagonal());
      S.DiagonalMatrix.setEvaluator(new DiagonalMatrix());
      S.SavitzkyGolayMatrix.setEvaluator(new SavitzkyGolayMatrix());
      S.Dimensions.setEvaluator(new Dimensions());
      S.Dot.setEvaluator(new Dot());
      S.Eigensystem.setEvaluator(new Eigensystem());
      S.Eigenvalues.setEvaluator(new Eigenvalues());
      S.Eigenvectors.setEvaluator(new Eigenvectors());
      S.FourierMatrix.setEvaluator(new FourierMatrix());
      S.FromPolarCoordinates.setEvaluator(new FromPolarCoordinates());
      S.FromSphericalCoordinates.setEvaluator(new FromSphericalCoordinates());
      S.HessenbergDecomposition.setEvaluator(new HessenbergDecomposition());
      S.HadamardMatrix.setEvaluator(new HadamardMatrix());
      S.HankelMatrix.setEvaluator(new HankelMatrix());
      S.HilbertMatrix.setEvaluator(new HilbertMatrix());
      S.IdentityMatrix.setEvaluator(new IdentityMatrix());
      S.Inner.setEvaluator(new Inner());
      S.Inverse.setEvaluator(new Inverse());
      S.JacobiMatrix.setEvaluator(new JacobiMatrix());
      S.LeastSquares.setEvaluator(new LeastSquares());
      S.LinearSolve.setEvaluator(new LinearSolve());
      S.LinearSolveFunction.setEvaluator(new LinearSolveFunction());
      S.LowerTriangularize.setEvaluator(new LowerTriangularize());
      S.LUDecomposition.setEvaluator(new LUDecomposition());
      S.MatrixMinimalPolynomial.setEvaluator(new MatrixMinimalPolynomial());
      S.MatrixPower.setEvaluator(new MatrixPower());
      S.MatrixRank.setEvaluator(new MatrixRank());
      S.Minors.setEvaluator(new Minors());
      S.Norm.setEvaluator(new Norm());
      S.Normalize.setEvaluator(new Normalize());
      S.NullSpace.setEvaluator(new NullSpace());
      S.Orthogonalize.setEvaluator(new Orthogonalize());
      S.PauliMatrix.setEvaluator(new PauliMatrix());
      S.PseudoInverse.setEvaluator(PseudoInverse.CONST);
      S.Projection.setEvaluator(new Projection());
      S.QRDecomposition.setEvaluator(new QRDecomposition());
      S.RiccatiSolve.setEvaluator(new RiccatiSolve());
      S.RowReduce.setEvaluator(new RowReduce());
      S.SchurDecomposition.setEvaluator(new SchurDecomposition());
      S.SingularValueDecomposition.setEvaluator(new SingularValueDecomposition());
      S.SingularValueList.setEvaluator(new SingularValueList());
      S.ToeplitzMatrix.setEvaluator(new ToeplitzMatrix());
      S.ToPolarCoordinates.setEvaluator(new ToPolarCoordinates());
      S.ToSphericalCoordinates.setEvaluator(new ToSphericalCoordinates());
      S.Tr.setEvaluator(new Tr());
      S.Transpose.setEvaluator(new Transpose());
      S.UpperTriangularize.setEvaluator(new UpperTriangularize());
      S.UnitVector.setEvaluator(new UnitVector());
      S.VandermondeMatrix.setEvaluator(new VandermondeMatrix());
      S.VectorAngle.setEvaluator(new VectorAngle());
    }
  }


  /**
   *
   *
   * <pre>
   * Inner(f, x, y, g)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes a generalised inner product of <code>x</code> and <code>y</code>, using a
   * multiplication function <code>f</code> and an addition function <code>g</code>.
   *
   * </blockquote>
   *
   * <pre>
   * &gt;&gt; Inner(f, {a, b}, {x, y}, g)
   * g(f(a, x), f(b, y))
   * </pre>
   *
   * <p>
   * 'Inner' can be used to compute a dot product:
   *
   * <pre>
   * &gt;&gt; Inner(Times, {a, b}, {c, d}, Plus) == {a, b} . {c, d}
   * True
   * </pre>
   *
   * <p>
   * The inner product of two boolean matrices:
   *
   * <pre>
   * &gt;&gt; Inner(And, {{False, False}, {False, True}}, {{True, False}, {True, True}}, Or)
   * {{False, False}, {True, True}}
   * </pre>
   */
  private static class Inner extends AbstractFunctionEvaluator {

    private static class InnerAlgorithm {
      final IExpr f;
      final IExpr g;
      final IExpr head;
      final IAST list1;
      final IAST list2;
      int list2Dim0;

      private InnerAlgorithm(final IExpr f, final IAST list1, final IAST list2, final IExpr g) {
        this.f = f;
        this.list1 = list1;
        this.list2 = list2;
        this.g = g;
        this.head = list2.head();
      }

      private IAST inner() {
        IntArrayList list1Dimensions =
            LinearAlgebraUtil.dimensions(list1, list1.head(), Integer.MAX_VALUE);
        IntArrayList list2Dimensions =
            LinearAlgebraUtil.dimensions(list2, list2.head(), Integer.MAX_VALUE);
        list2Dim0 = list2Dimensions.getInt(0);
        return recursionInner(new IntArrayList(), new IntArrayList(),
            list1Dimensions.subList(0, list1Dimensions.size() - 1),
            list2Dimensions.subList(1, list2Dimensions.size()));
      }

      private IAST recursionInner(IntList list1Cur, IntList list2Cur, IntList list1RestDimensions,
          IntList list2RestDimensions) {
        if (list1RestDimensions.size() > 0) {
          int size = list1RestDimensions.getInt(0) + 1;
          return F.mapRange(head, 1, size, i -> {
            IntArrayList list1CurClone = new IntArrayList(list1Cur);
            list1CurClone.add(i);
            IAST recursionInner = recursionInner(list1CurClone, list2Cur,
                list1RestDimensions.subList(1, list1RestDimensions.size()), list2RestDimensions);
            if (recursionInner.isPresent()) {
              return recursionInner;
            }
            return null;
          });
        } else if (list2RestDimensions.size() > 0) {
          int size = list2RestDimensions.getInt(0) + 1;
          return F.mapRange(head, 1, size, i -> {
            IntArrayList list2CurClone = new IntArrayList(list2Cur);
            list2CurClone.add(i);
            IAST recursionInner = recursionInner(list1Cur, list2CurClone, list1RestDimensions,
                list2RestDimensions.subList(1, list2RestDimensions.size()));
            if (recursionInner.isPresent()) {
              return recursionInner;
            }
            return null;
          });
        } else {
          try {
            int size = list2Dim0 + 1;
            IASTAppendable part = F.ast(g, size);
            return part.appendArgs(size, i -> summand(list1Cur, list2Cur, i));
            // for (int i = 1; i < size; i++) {
            // part.append(summand(list1Cur, list2Cur, i));
            // }
            // return part;
          } catch (IndexOutOfBoundsException ioobe) {
            // TODO Length `1` of dimension `2` in `3` is incommensurate with length `4` of
            // dimension `5` in `6`.
            return Errors.printMessage(S.Inner, "incom", F.CEmptyList, EvalEngine.get());
          }
        }
      }

      private IAST summand(IntList list1Cur, IntList list2Cur, final int i) {
        IASTAppendable result = F.ast(f, 2);
        IntArrayList list1CurClone = new IntArrayList(list1Cur);
        list1CurClone.add(i);
        result.append(list1.getPart(list1CurClone.toIntArray()));
        IntArrayList list2CurClone = new IntArrayList(list2Cur);
        list2CurClone.add(0, i);
        result.append(list2.getPart(list2CurClone.toIntArray()));
        return result;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg2 = ast.arg2();
      IExpr arg3 = ast.arg3();
      if ((arg2.isAST() || arg2.isSparseArray()) //
          && (arg3.isAST() || arg3.isSparseArray())) {
        IExpr f = ast.arg1();
        IAST list1 = (IAST) arg2.normal(false);
        IAST list2 = (IAST) arg3.normal(false);
        IExpr g;
        if (ast.isAST3()) {
          g = S.Plus;
        } else {
          g = ast.arg4();
        }
        IExpr head2 = list2.head();
        if (!list1.head().equals(head2)) {
          return F.NIL;
        }
        IntArrayList dim1 = LinearAlgebraUtil.dimensions(list1);
        IntArrayList dim2 = LinearAlgebraUtil.dimensions(list2);
        if (dim1.size() == 0) {
          // Nonatomic expression expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Inner, "normal", list1, 2, EvalEngine.get());
        }
        if (dim2.size() == 0) {
          // Nonatomic expression expected at position `1` in `2`.
          return Errors.printPositionMessage(S.Inner, "normal", list2, 3, EvalEngine.get());
        }
        int dimSize1 = dim1.getInt(dim1.size() - 1);
        int dimSize2 = dim2.getInt(0);
        if (dimSize1 != dimSize2) {
          // Length `1` of dimension `2` in `3` is incommensurate with length `4` of dimension `5`
          // in `6`.
          return Errors.printMessage(S.Inner, "incom",
              F.List(F.ZZ(dimSize1), F.ZZ(dim1.size()), list1, F.C1, F.ZZ(dimSize2), list2),
              EvalEngine.get());
        }
        // if (list1.size() == list2.size()) {
        InnerAlgorithm ic = new InnerAlgorithm(f, list1, list2, g);
        return ic.inner();
        // }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_3_4;
    }
  }


  /**
   *
   *
   * <pre>
   * Inverse(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the inverse of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Invertible_matrix">Wikipedia - Invertible matrix</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Inverse({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})
   * {{-3,2,0},
   *  {2,-1,0},
   *  {1,-2,1}}
   * </pre>
   *
   * <p>
   * The matrix <code>{{1, 0}, {0, 0}}</code> is singular.
   *
   * <pre>
   * &gt;&gt; Inverse({{1, 0}, {0, 0}})
   * Inverse({{1, 0}, {0, 0}})
   *
   * &gt;&gt; Inverse({{1, 0, 0}, {0, Sqrt(3)/2, 1/2}, {0,-1 / 2, Sqrt(3)/2}})
   * {{1,0,0},
   *  {0,Sqrt(3)/2,-1/2},
   *  {0,1/2,Sqrt(3)/2}}
   * </pre>
   *
   * <p>
   * The inverse of a matrix with symbolic entries is the adjugate over the determinant, so every
   * entry is a single fraction over the common determinant.
   *
   * <pre>
   * &gt;&gt; Inverse({{u, v}, {v, u}})
   * {{u/(u^2-v^2),-v/(u^2-v^2)},
   *  {-v/(u^2-v^2),u/(u^2-v^2)}}
   * </pre>
   */
  public static class Inverse extends AbstractMatrix1Matrix {

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, final IAST originalAST) {
      IExpr arg1 = ast.arg1();
      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        return SymbolicArrayFunctions.inverseSymbolic(arg1, engine);
      }
      IInteger modulus = modulusOption(options[2]);
      if (modulus != null) {
        return inverseModulus(arg1, modulus, engine);
      }
      return super.evaluate(ast, argSize, options, engine, originalAST);
    }

    /**
     * Invert the matrix over the integers modulo <code>modulus</code>, by reducing the matrix
     * augmented with the identity matrix.
     */
    private static @AllowNIL IExpr inverseModulus(IExpr arg1, IInteger modulus, EvalEngine engine) {
      int[] dim = Convert.checkNonEmptySquareMatrix(S.Inverse, arg1);
      if (dim == null) {
        return F.NIL;
      }
      IInteger[][] matrix = modularMatrix((IAST) arg1.normal(false), modulus);
      if (matrix == null) {
        return F.NIL;
      }
      final int n = dim[0];
      IInteger[][] augmented = new IInteger[n][2 * n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          augmented[i][j] = matrix[i][j];
          augmented[i][n + j] = i == j ? F.C1 : F.C0;
        }
      }
      int[] pivotColumns = modularRowReduce(augmented, modulus);
      if (pivotColumns == null || pivotColumns.length != n) {
        return modularFailed(S.Inverse, arg1, modulus, engine);
      }
      for (int i = 0; i < n; i++) {
        if (pivotColumns[i] != i) {
          return modularFailed(S.Inverse, arg1, modulus, engine);
        }
      }
      IASTAppendable result = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        final int row = i;
        result.append(F.mapRange(0, n, j -> augmented[row][n + j]));
      }
      result.isMatrix(true);
      return result;
    }

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptySquareMatrix(S.Inverse, arg1);
    }

    @Override
    public FieldMatrix<IExpr> matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
      return inverseMatrix(matrix, zeroChecker);
    }

    @Override
    public RealMatrix realMatrixEval(RealMatrix matrix) {
      // the threshold of the decomposition is absolute; for the scaled columns it is relative
      final int[] exponents = columnExponents(matrix);
      final org.hipparchus.linear.LUDecomposition lu =
          new org.hipparchus.linear.LUDecomposition(scaleColumns(matrix, exponents));
      DecompositionSolver solver = lu.getSolver();
      if (!solver.isNonSingular()) {
        // Matrix `1` is singular.
        Errors.printMessage(S.Inverse, "sing", F.list(Convert.matrix2List(matrix, false)),
            EvalEngine.get());
        return null;
      }
      // the inverse of A.C is C^-1.A^-1: row j of A^-1 is row j of it times the factor of column j
      final RealMatrix inverse = solver.getInverse();
      for (int j = 0; j < exponents.length; j++) {
        if (exponents[j] != 0) {
          for (int k = 0; k < inverse.getColumnDimension(); k++) {
            inverse.setEntry(j, k, Math.scalb(inverse.getEntry(j, k), -exponents[j]));
          }
        }
      }
      return inverse;
    }

    @Override
    public FieldMatrix<Complex> complexMatrixEval(FieldMatrix<Complex> matrix) {
      final PivotedLU<Complex> solver = PivotedLU.of(matrix);
      if (!solver.isNonSingular()) {
        // Matrix `1` is singular.
        Errors.printMessage(S.Inverse, "sing", F.list(Convert.complexMatrix2List(matrix)),
            EvalEngine.get());
        return null;
      }
      return solver.getInverse();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.ZeroTest, S.Tolerance, S.Modulus},
          new IExpr[] {S.Automatic, S.Automatic, F.C0});
    }
  }


  /**
   *
   *
   * <pre>
   * JacobiMatrix(matrix, var)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * creates a Jacobian matrix.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Jacobian">Wikipedia - Jacobian</a>
   * </ul>
   */
  private static class JacobiMatrix extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isVector() >= 0) {
        IAST variables = F.NIL;
        if (ast.arg2().isSymbol()) {
          variables = F.CEmptyList;
        } else if (ast.arg2().isList() && ast.arg2().size() > 1) {
          variables = (IAST) ast.arg2();
        }
        if (variables.isPresent()) {
          int variablesSize = variables.size();
          if (ast.arg1().isAST()) {
            IAST vector = (IAST) ast.arg1();
            int vectorSize = vector.size();
            final IAST vars = variables;
            return F.mapRange(1, vectorSize,
                i -> F.mapRange(1, variablesSize, j -> F.D(vector.get(i), vars.get(j))));
          } else {
            FieldVector<IExpr> vector = Convert.list2Vector(ast.arg1());
            if (vector != null) {
              int vectorSize = vector.getDimension();
              final IAST vars = variables;
              return F.mapRange(1, vectorSize,
                  i -> F.mapRange(1, variablesSize, j -> F.D(vector.getEntry(i), vars.get(j))));
            }
          }
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }


  /**
   *
   *
   * <pre>
   * LeastSquares(matrix, right)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * solves the linear least-squares problem 'matrix . x = right'.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LeastSquares(Table(Complex(i,Rational(2 * i + 2 + j, 1 + 9 * i + j)),{i,0,3},{j,0,2}), {1,1,1,1})
   * {-1577780898195/827587904419-I*11087326045520/827587904419,35583840059240/5793115330933+I*275839049310660/5793115330933,-3352155369084/827587904419-I*2832105547140/827587904419}
   * </pre>
   */
  private static class LeastSquares extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST3()) {
        // the exact and the pseudo-inverse solutions have no tolerance to set
        return ast.arg3().isRuleAST() && ast.arg3().first() == S.Tolerance
            ? F.binaryAST2(S.LeastSquares, ast.arg1(), ast.arg2())
            : F.NIL;
      }
      final boolean columns = ast.arg2().isMatrix() != null;
      if (ast.arg1().isMatrix() != null && (columns || ast.arg2().isVector() >= 0)) {
        final IAST matrix = (IAST) ast.arg1().normal(false);
        final IAST vector = (IAST) ast.arg2().normal(false);
        if (matrix.isList() && vector.isList()) {
          if (matrix.argSize() != vector.argSize()) {
            // Coefficient matrix and target vector or matrix do not have the same dimensions.
            return Errors.printMessage(ast.topHead(), "lslc", F.CEmptyList, engine);
          }
          try {
            if (matrix.isNumericMode() || vector.isNumericMode()) {
              RealMatrix realMatrix = columns ? null : ast.arg1().toRealMatrix();
              if (realMatrix != null) {
                RealVector realVector = ast.arg2().toRealVector();
                if (realVector != null) {
                  // for numerical stability use: Dot(PseudoInverse(matrix), vector)
                  realMatrix = PseudoInverse.CONST.realMatrixEval(realMatrix);
                  if (realMatrix != null) {
                    return new ASTRealVector(realMatrix.operate(realVector), false);
                  }
                }
              }
              if (!hasNumericEntries(matrix) || !hasNumericEntries(vector)) {
                return F.NIL;
              }
              // several right hand sides as the columns of a matrix, or complex numbers
              IExpr solution = LinearAlgebraUtil.dotTogether(engine,
                  F.PseudoInverse(matrix.isNumericMode() ? matrix : engine.evalN(matrix)), vector);
              return solution.isFree(S.PseudoInverse) && solution.isFree(S.Dot) ? solution : F.NIL;
            }
          } catch (MathIllegalArgumentException miae) {
            // `1`.
            return Errors.printMessage(ast.topHead(), "error", F.list(F.$str(miae.getMessage())),
                engine);
          } catch (final MathRuntimeException mre) {
            // org.hipparchus.exception.MathIllegalArgumentException: inconsistent dimensions: 0 !=
            // 3
            return Errors.printMessage(ast.topHead(), mre, engine);
          } catch (final ClassCastException | IndexOutOfBoundsException e) {
            return Errors.printMessage(ast.topHead(), e, engine);
          }
          try {
            IAST matrixTransposed = (IAST) S.ConjugateTranspose.of(engine, matrix);
            IExpr normalMatrix =
                engine.evaluate(F.ConjugateTranspose(LinearAlgebraUtil.dotTogether(engine,
                    matrixTransposed, matrix)));
            IExpr right = LinearAlgebraUtil.dotTogether(engine, matrixTransposed, vector);
            IExpr solution = engine.evaluate(F.Expand(F.LinearSolve(normalMatrix, right)));
            if (columns && !solution.isFree(S.LinearSolve)) {
              // a singular matrix has solutions for each single column
              solution = solveColumns(normalMatrix, right, engine);
            }
            return solution.isFree(S.LinearSolve) ? solution : F.NIL;
          } catch (final ClassCastException | IndexOutOfBoundsException e) {
            return Errors.printMessage(ast.topHead(), e, engine);
          }
        }
      }

      return F.NIL;
    }

    /** The matrix whose columns solve the equations for the single columns of the right side. */
    private static @AllowNIL IExpr solveColumns(IExpr matrix, IExpr right, EvalEngine engine) {
      final IExpr rows = engine.evaluate(F.Transpose(right));
      if (!rows.isListOfLists()) {
        return F.NIL;
      }
      final IASTAppendable solutions = F.ListAlloc(rows.argSize());
      for (IExpr row : (IAST) rows) {
        engine.checkTimeLimit();
        final IExpr solution = engine.evaluate(F.Expand(F.LinearSolve(matrix, row)));
        if (!solution.isList()) {
          return F.NIL;
        }
        solutions.append(solution);
      }
      return engine.evaluate(F.Transpose(solutions));
    }

    /** Whether the elements of a vector, or of the rows of a matrix, are numeric values. */
    private static boolean hasNumericEntries(IAST list) {
      return list.forAll(x -> x.isList() ? hasNumericEntries((IAST) x) : x.isNumericFunction(true));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   *
   *
   * <pre>
   * LinearSolve(matrix, right)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * solves the linear equation system 'matrix . x = right' and returns one corresponding solution
   * <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; LinearSolve({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}}, {1, 2, 3})
   * {0,1,2}
   * </pre>
   *
   * <p>
   * Test the solution:
   *
   * <pre>
   * &gt;&gt; {{1, 1, 0}, {1, 0, 1}, {0, 1, 1}} . {0, 1, 2}
   * {1,2,3}
   * </pre>
   *
   * <p>
   * If there are several solutions, one arbitrary solution is returned:
   *
   * <pre>
   * &gt;&gt; LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, 1, 1})
   * {-1,1,0}
   * </pre>
   *
   * <p>
   * Infeasible systems are reported:
   *
   * <pre>
   * &gt;&gt; LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, -2, 3})
   *  : Linear equation encountered that has no solution.
   * LinearSolve({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {1, -2, 3})
   * </pre>
   *
   * <p>
   * Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.
   *
   * <pre>
   * &gt;&gt; LinearSolve({1, {2}}, {1, 2})
   * LinearSolve({1, {2}}, {1, 2})
   * &gt;&gt; LinearSolve({{1, 2}, {3, 4}}, {1, {2}})
   * LinearSolve({{1, 2}, {3, 4}}, {1, {2}})
   * </pre>
   */
  private static class LinearSolve extends AbstractFunctionOptionEvaluator {

    /**
     * The solver of a matrix over the integers modulo <code>modulus</code>, kept in a
     * <code>LinearSolveFunction</code>. <code>LinearSolveFunction</code> calls
     * {@link #linearSolveModulus(IExpr, IExpr, int[], IInteger, EvalEngine)} directly; the field
     * solver methods do the same and throw a {@link MathIllegalStateException} if there is no
     * solution.
     */
    private static final class ModularSolver implements FieldDecompositionSolver<IExpr> {
      final IExpr matrix;
      final int[] matrixDims;
      final IInteger modulus;

      ModularSolver(IExpr matrix, int[] matrixDims, IInteger modulus) {
        this.matrix = matrix;
        this.matrixDims = matrixDims;
        this.modulus = modulus;
      }

      private IExpr solveList(IExpr b) {
        IExpr solution = linearSolveModulus(matrix, b, matrixDims, modulus, EvalEngine.get());
        if (!solution.isList()) {
          throw new MathIllegalStateException(LocalizedCoreFormats.SINGULAR_MATRIX);
        }
        return solution;
      }

      @Override
      public FieldVector<IExpr> solve(FieldVector<IExpr> b) {
        return Convert.list2Vector(solveList(Convert.vector2List(b)));
      }

      @Override
      public FieldMatrix<IExpr> solve(FieldMatrix<IExpr> b) {
        return Convert.list2Matrix(solveList(Convert.matrix2List(b, false)));
      }

      @Override
      public boolean isNonSingular() {
        return matrixDims[0] == matrixDims[1];
      }

      @Override
      public FieldMatrix<IExpr> getInverse() {
        if (!isNonSingular()) {
          throw new MathIllegalStateException(LocalizedCoreFormats.SINGULAR_MATRIX);
        }
        final int n = matrixDims[0];
        IAST identity = F.mapRange(0, n, i -> F.mapRange(0, n, j -> i == j ? F.C1 : F.C0));
        return Convert.list2Matrix(solveList(identity));
      }

      @Override
      public int getRowDimension() {
        return matrixDims[0];
      }

      @Override
      public int getColumnDimension() {
        return matrixDims[1];
      }
    }

    /**
     * <code>LinearSolve(matrix, Modulus -&gt; n)</code>: a <code>LinearSolveFunction</code> which
     * solves over the integers modulo <code>n</code>. A square matrix must be invertible modulo
     * <code>n</code>.
     */
    private static @AllowNIL IExpr modularLinearSolveFunction(IAST ast, int[] matrixDims,
        IInteger modulus, EvalEngine engine) {
      if (matrixDims[0] > matrixDims[1]) {
        // no LinearSolveFunction can be created for a matrix with more rows than columns
        return Errors.printMessage(ast.topHead(), "nodim", F.List(ast), engine);
      }
      IInteger[][] m = modularMatrix((IAST) ast.arg1().normal(false), modulus);
      if (m == null) {
        return F.NIL;
      }
      if (matrixDims[0] == matrixDims[1]) {
        int[] pivotColumns = modularRowReduce(m, modulus);
        boolean invertible = pivotColumns != null && pivotColumns.length == matrixDims[0];
        for (int i = 0; invertible && i < pivotColumns.length; i++) {
          invertible = pivotColumns[i] == i;
        }
        if (!invertible) {
          // Matrix `1` is singular.
          return Errors.printMessage(ast.topHead(), "sing1", F.list(ast.arg1()), engine);
        }
      }
      return LinearSolveFunctionExpr.createIExpr(
          new ModularSolver(ast.arg1(), matrixDims, modulus), engine.getNumericPrecision(), true);
    }

    /**
     * Solve <code>matrix . x == b</code> over the integers modulo <code>modulus</code> for a vector
     * <code>b</code>, or for each column of a matrix <code>b</code>.
     */
    private static @AllowNIL IExpr linearSolveModulus(IExpr arg1, IExpr b, int[] matrixDims,
        IInteger modulus, EvalEngine engine) {
      if (b.isVector() >= 0) {
        return linearSolveModulus(arg1, (IAST) b.normal(false), matrixDims, modulus, engine);
      }
      int[] rightDims = b.isMatrix(false);
      if (rightDims == null) {
        return F.NIL;
      }
      // a matrix right hand side: one solution for each of its columns
      final IAST right = (IAST) b.normal(false);
      IASTAppendable solutions = F.ListAlloc(rightDims[1]);
      for (int c = 1; c <= rightDims[1]; c++) {
        final int column = c;
        IAST vector = F.mapRange(1, rightDims[0] + 1, r -> ((IAST) right.get(r)).get(column));
        IExpr solution = linearSolveModulus(arg1, vector, matrixDims, modulus, engine);
        if (!solution.isList()) {
          return F.NIL;
        }
        solutions.append(solution);
      }
      return engine.evaluate(F.Transpose(solutions));
    }

    /**
     * Solve <code>matrix . x == vector</code> over the integers modulo <code>modulus</code> by
     * reducing the augmented matrix. If the system is underdetermined, the free variables are set
     * to <code>0</code>, which is the convention the exact case uses too.
     */
    private static @AllowNIL IExpr linearSolveModulus(IExpr arg1, IAST vector, int[] matrixDims,
        IInteger modulus, EvalEngine engine) {
      final int rows = matrixDims[0];
      final int cols = matrixDims[1];
      if (vector.argSize() != rows) {
        // Coefficient matrix and target vector or matrix do not have the same dimensions.
        return Errors.printMessage(S.LinearSolve, "lslc", F.CEmptyList, engine);
      }
      IInteger[][] m = modularMatrix((IAST) arg1.normal(false), modulus);
      if (m == null) {
        return F.NIL;
      }
      IInteger[][] augmented = new IInteger[rows][cols + 1];
      for (int i = 0; i < rows; i++) {
        System.arraycopy(m[i], 0, augmented[i], 0, cols);
        IInteger value = modularValue(vector.get(i + 1), modulus);
        if (value == null) {
          return F.NIL;
        }
        augmented[i][cols] = value;
      }
      int[] pivotColumns = modularRowReduce(augmented, modulus);
      if (pivotColumns == null) {
        return modularFailed(S.LinearSolve, arg1, modulus, engine);
      }
      IInteger[] solution = new IInteger[cols];
      Arrays.fill(solution, F.C0);
      for (int i = 0; i < pivotColumns.length; i++) {
        if (pivotColumns[i] == cols) {
          // the pivot is in the right hand side column, so the system is inconsistent
          // Linear equation encountered that has no solution.
          return Errors.printMessage(S.LinearSolve, "nosol", F.CEmptyList, engine);
        }
        solution[pivotColumns[i]] = augmented[i][cols];
      }
      return F.mapRange(0, cols, i -> solution[i]);
    }

    /** The unique solution of a nonsingular rational system, or {@link F#NIL}. */
    private static @AllowNIL IExpr exactRationalSolve(IExpr matrixList, IExpr vectorList) {
      final FieldMatrix<IExpr> matrix = Convert.list2Matrix(matrixList, false);
      final FieldVector<IExpr> vector = Convert.list2Vector(vectorList);
      if (matrix == null || vector == null) {
        return F.NIL;
      }
      final IExpr[] solution = FractionFreeElimination.solve(matrix, vector.toArray());
      if (solution == null) {
        return F.NIL;
      }
      return F.List(solution);
    }

    /**
     * The solution of a system with a sparse matrix and a vector of inexact numbers, see
     * {@link SparseLinearSolver}: at machine precision, or at the lowest precision of the numbers
     * of arbitrary precision.
     *
     * @param declined set to <code>true</code> if the system is of this kind but the solver
     *        declined it
     * @return {@link F#NIL} if the system isn't of this kind or the solver declined
     */
    private static @AllowNIL IExpr sparseNumericSolve(SparseArrayExpr matrix, IExpr vector,
        boolean[] declined, EvalEngine engine) {
      IExpr b = vector.isSparseArray() ? vector.normal(false) : vector;
      if (!b.isList() || !((IAST) b).forAll(IExpr::isReal)) {
        return F.NIL;
      }
      long[] precision = {Long.MAX_VALUE};
      boolean[] inexact = {false};
      java.util.function.Consumer<IExpr> track = x -> {
        if (x instanceof ApfloatNum) {
          inexact[0] = true;
          precision[0] = Math.min(precision[0], x.determinePrecision(false));
        } else if (x.isInexactNumber()) {
          inexact[0] = true;
          precision[0] = ParserConfig.MACHINE_PRECISION;
        }
      };
      ((IAST) b).forEach(track);
      for (org.matheclipse.parser.trie.TrieNode<int[], IExpr> entry : matrix.toData().nodeSet()) {
        track.accept(entry.getValue());
      }
      if (!inexact[0] || precision[0] <= 0L || precision[0] == Long.MAX_VALUE) {
        return F.NIL;
      }
      SparseLinearSolver solver = SparseLinearSolver.of(matrix, precision[0], engine);
      IExpr solution = solver == null ? F.NIL : solver.solve((IAST) b, precision[0]);
      declined[0] = solution.isNIL();
      return solution;
    }

    /**
     * The unique solution of a nonsingular system with exact symbolic entries (algebraic numbers
     * or parameters) as <code>adjugate . vector / determinant</code>: one division per entry
     * against the common denominator. An elimination divides at every pivot, and its entries grow
     * with every step when the field arithmetic isn't reduced.
     *
     * @return {@link F#NIL} if the matrix has inexact or no symbolic entries, is singular, or the
     *         cofactor expansion grows past its budget
     */
    private static @AllowNIL IExpr cramerSolve(IExpr matrixList, IExpr vectorList,
        Predicate<IExpr> zeroChecker, EvalEngine engine) {
      final FieldMatrix<IExpr> matrix = Convert.list2Matrix(matrixList, false);
      final FieldVector<IExpr> vector = Convert.list2Vector(vectorList);
      if (matrix == null || vector == null || !isSymbolicMatrix(matrix)
          || !matrixList.isFree(IExpr::isInexactNumber, false)
          || !vectorList.isFree(IExpr::isInexactNumber, false)) {
        return F.NIL;
      }
      final SymbolicDeterminant expansion = SymbolicDeterminant.create(matrix, engine);
      if (expansion == null) {
        return F.NIL;
      }
      final IExpr det = expansion.determinant();
      if (det.isNIL()) {
        return F.NIL;
      }
      final IExpr expandedDet = engine.evaluate(F.Expand(det));
      if (expandedDet.isZero() || zeroChecker.test(expandedDet)) {
        // singular: the row reduction finds the solutions or reports that there is none
        return F.NIL;
      }
      final IExpr[][] adjugate = expansion.adjugate();
      if (adjugate == null) {
        return F.NIL;
      }
      final int n = matrix.getRowDimension();
      final IASTAppendable result = F.ListAlloc(n);
      for (int i = 0; i < n; i++) {
        final IASTAppendable sum = F.PlusAlloc(n);
        for (int j = 0; j < n; j++) {
          sum.append(F.Times(adjugate[i][j], vector.getEntry(j)));
        }
        final IExpr numerator = engine.evaluate(F.Expand(sum));
        result.append(engine.evaluate(F.Together(F.Divide(numerator, expandedDet))));
      }
      return result;
    }

    /** The order of a sparse numerical system above which the dense path isn't taken. */
    private static final int MAX_DENSE_FALLBACK = 2000;

    /** The values of the option <code>Method</code> for LinearSolve. */
    private static final java.util.Set<String> METHODS = java.util.Set.of("Cholesky",
        "Multifrontal", "Krylov", "CofactorExpansion", "OneStepRowReduction",
        "DivisionFreeRowReduction", "Direct", "IterativeRefinement", "Banded");

    /**
     * Whether the matrix can be solved with the given <code>Method</code>: an unknown method,
     * <code>"Cholesky"</code> for a matrix which is not Hermitian and positive definite, and
     * <code>"Banded"</code> for entries which are not machine numbers are reported and leave
     * LinearSolve unevaluated. The method itself doesn't change how the system is solved.
     */
    private static boolean validMethod(IExpr matrix, IExpr method, EvalEngine engine) {
      String name = method.isString() ? method.toString()
          : method.isSymbol() ? ((ISymbol) method).getSymbolName() : "";
      if (method.isList() && method.argSize() > 0 && method.first().isString()) {
        // Method -> {"Krylov", options...}
        name = method.first().toString();
      }
      if (name.equals("Automatic")) {
        return true;
      }
      if (!METHODS.contains(name)) {
        // The value of the option Method -> `1` should be Cholesky, ... or Automatic.
        Errors.printOptionValue(S.LinearSolve, "rmeth", S.Method, method, engine);
        return false;
      }
      if (matrix.isMatrix() == null) {
        return true;
      }
      if (name.equals("Cholesky")) {
        if (!engine.evalTrue(F.unaryAST1(S.HermitianMatrixQ, matrix))) {
          // The matrix `1` is not hermitian or real and symmetric.
          Errors.printMessage(S.LinearSolve, "herm", F.list(matrix), engine);
          return false;
        }
        if (!engine.evalTrue(F.unaryAST1(S.PositiveDefiniteMatrixQ, matrix))) {
          // The matrix `1` is not positive definite.
          Errors.printMessage(S.LinearSolve, "npdef", F.list(matrix), engine);
          return false;
        }
      } else if (name.equals("Banded")) {
        IExpr entries = engine.evaluate(F.Flatten(matrix));
        if (!entries.isList() || !((IAST) entries)
            .forAll(x -> x.isReal() && !x.isRational() || x.isComplexNumeric())) {
          // The method "Banded" accepts only matrices with elements that are machine-real or
          // machine-complex numbers.
          Errors.printMessage(S.LinearSolve, "bdnmt", F.CEmptyList, engine);
          return false;
        }
      }
      return true;
    }

    /**
     * A system with machine numbers and exact numbers gets machine numbers only: one machine number
     * makes every component of the solution a machine number, also the ones which don't depend on
     * it. Entries with variables are not changed.
     *
     * @return <code>ast</code> if there is no machine number, no exact number or a number of another
     *         precision
     */
    private static IAST machineSystem(IAST ast, int argSize, EvalEngine engine) {
      boolean machine = false;
      boolean exact = false;
      for (int i = 1; i <= argSize; i++) {
        IExpr arg = ast.get(i);
        if (!arg.isList()) {
          return ast;
        }
        for (IExpr row : (IAST) arg) {
          IAST entries = row.isList() ? (IAST) row : F.list(row);
          for (IExpr entry : entries) {
            if (entry.isMachineNumber()) {
              machine = true;
            } else if (entry.isExactNumber()) {
              exact = true;
            } else if (entry.isNumber()) {
              return ast;
            } else if (entry.isNumericFunction(true)) {
              exact = true;
            }
          }
        }
      }
      if (!machine || !exact) {
        return ast;
      }
      IASTMutable result = ast.copy();
      for (int i = 1; i <= argSize; i++) {
        result.set(i, ((IAST) ast.get(i)).map(row -> row.isList() //
            ? ((IAST) row).map(entry -> machineNumber(entry, engine))
            : machineNumber(row, engine)));
      }
      return result;
    }

    private static IExpr machineNumber(IExpr entry, EvalEngine engine) {
      return entry.isNumericFunction(true) ? engine.evalN(entry) : entry;
    }

    private static @AllowNIL IExpr createLinearSolveFunction(final IAST ast, final int argSize,
        final int[] matrixDims, Predicate<IExpr> zeroChecker, EvalEngine engine) {
      if (matrixDims[0] > matrixDims[1]) {
        if (argSize == 1) {
          // no LinearSolveFunction can be created for a matrix with more rows than columns
          return Errors.printMessage(ast.topHead(), "nodim", F.List(ast), engine);
        }
        // an overdetermined system is solved by row reducing the augmented matrix
        return F.NIL;
      }
      final FieldMatrix<IExpr> matrix = Convert.list2Matrix(ast.arg1(), false);
      if (matrix != null) {
        FieldDecompositionSolver<IExpr> solver =
            matrix.isSquare() ? PivotedLU.of(matrix, zeroChecker)
                : new FieldLUDecomposition<IExpr>(matrix, zeroChecker, false).getSolver();
        if (solver.isNonSingular()) {
          return LinearSolveFunctionExpr.createIExpr(solver, engine.getNumericPrecision(),
              ast.arg1().isFree(x -> x.isInexactNumber(), false));
        }
        if (ast.isAST1()) {
          return Errors.printMessage(ast.topHead(), "sing1", F.list(ast.arg1()), engine);
        }
        return F.NIL;
      }
      final FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(ast.arg1());
      if (complexMatrix != null) {
        FieldDecompositionSolver<Complex> solver = PivotedLU.of(complexMatrix);
        if (solver.isNonSingular()) {
          return LinearSolveFunctionExpr.createComplex(solver);
        }
      }
      return F.NIL;
    }

    /**
     * Solve <code>matrix . vector</code> for a <code>1 x 1</code> matrix
     *
     * @param matrix
     * @param vector
     * @param engine
     * @return
     */
    private IExpr eval1x1Matrix(FieldMatrix<IExpr> matrix, FieldVector<IExpr> vector,
        EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(matrix.getColumnDimension());
      IExpr a = matrix.getEntry(0, 0);
      IExpr x = vector.getEntry(0);
      // x/a
      IExpr row = F.Divide(x, a);
      result.append(row);
      return solutionOrNil(result, matrix.getColumnDimension(), engine);
    }

    /**
     * Pad <code>result</code> with zeros to <code>columns</code> entries and evaluate it.
     *
     * @return {@link F#NIL} if an entry evaluates to <code>Indeterminate</code> or an infinity
     */
    private static @AllowNIL IExpr solutionOrNil(IASTAppendable result, int columns, EvalEngine engine) {
      for (int i = result.argSize(); i < columns; i++) {
        result.append(F.C0);
      }
      IExpr temp = engine.evalQuiet(result);
      if (temp.isAST()) {
        IAST ast = (IAST) temp;
        for (int k = 1; k < ast.size(); k++) {
          if (ast.get(k).isIndeterminate() || ast.get(k).isDirectedInfinity()) {
            return F.NIL;
          }
        }
      }
      return temp;
    }

    /**
     * Solve <code>matrix . vector</code> for a <code>2 x 2</code> matrix
     *
     * @param matrix
     * @param vector
     * @param engine
     * @return
     */
    private IExpr eval2x2Matrix(FieldMatrix<IExpr> matrix, FieldVector<IExpr> vector,
        EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(matrix.getColumnDimension());
      IExpr a = matrix.getEntry(0, 0);
      IExpr b = matrix.getEntry(0, 1);
      IExpr c = matrix.getEntry(1, 0);
      IExpr d = matrix.getEntry(1, 1);

      IExpr x = vector.getEntry(0);
      IExpr y = vector.getEntry(1);
      // (d*x-b*y)/((-b)*c+a*d)
      IExpr row = F.Times(F.Power(F.Plus(F.Times(F.CN1, b, c), F.Times(a, d)), -1),
          F.Plus(F.Times(d, x), F.Times(F.CN1, b, y)));
      result.append(row);
      // (c*x-a*y)/(b*c-a*d)
      row = F.Times(F.Power(F.Plus(F.Times(b, c), F.Times(F.CN1, a, d)), -1),
          F.Plus(F.Times(c, x), F.Times(F.CN1, a, y)));
      result.append(row);

      return solutionOrNil(result, matrix.getColumnDimension(), engine);
    }

    /**
     * Solve <code>matrix . vector</code> for a <code>3 x 3</code> matrix
     *
     * @param matrix
     * @param vector
     * @param engine
     * @return
     */
    private IExpr eval3x3Matrix(FieldMatrix<IExpr> matrix, FieldVector<IExpr> vector,
        EvalEngine engine) {
      IASTAppendable result = F.ListAlloc(matrix.getColumnDimension());
      IExpr a = matrix.getEntry(0, 0);
      IExpr b = matrix.getEntry(0, 1);
      IExpr c = matrix.getEntry(0, 2);
      IExpr d = matrix.getEntry(1, 0);
      IExpr e = matrix.getEntry(1, 1);
      IExpr f = matrix.getEntry(1, 2);
      IExpr g = matrix.getEntry(2, 0);
      IExpr h = matrix.getEntry(2, 1);
      IExpr i = matrix.getEntry(2, 2);

      IExpr x = vector.getEntry(0);
      IExpr y = vector.getEntry(1);
      IExpr z = vector.getEntry(2);
      // 1/(c*e*g-b*f*g-c*d*h+a*f*h+b*d*i-a*e*i)
      IExpr inverseDeterminant =
          F.Power(F.Plus(F.Times(c, e, g), F.Times(F.CN1, b, f, g), F.Times(F.CN1, c, d, h),
              F.Times(a, f, h), F.Times(b, d, i), F.Times(F.CN1, a, e, i)), -1);
      // (f*h*x-e*i*x-c*h*y+b*i*y+c*e*z-b*f*z)/(c*e*g-b*f*g-c*d*h+a*f*h+b*d*i-a*e*i)
      IExpr row = F.Times(inverseDeterminant, F.Plus(F.Times(f, h, x), F.Times(F.CN1, e, i, x),
          F.Times(F.CN1, c, h, y), F.Times(b, i, y), F.Times(c, e, z), F.Times(F.CN1, b, f, z)));
      result.append(row);
      // ((-f)*g*x+d*i*x+c*g*y-a*i*y-c*d*z+a*f*z)/(c*e*g-b*f*g-c*d*h+a*f*h+b*d*i-a*e*i)
      row = F.Times(inverseDeterminant, F.Plus(F.Times(F.CN1, f, g, x), F.Times(d, i, x),
          F.Times(c, g, y), F.Times(F.CN1, a, i, y), F.Times(F.CN1, c, d, z), F.Times(a, f, z)));
      result.append(row);
      // (e*g*x-d*h*x-b*g*y+a*h*y+b*d*z-a*e*z)/(c*e*g-b*f*g-c*d*h+a*f*h+b*d*i-a*e*i)
      row = F.Times(inverseDeterminant, F.Plus(F.Times(e, g, x), F.Times(F.CN1, d, h, x),
          F.Times(F.CN1, b, g, y), F.Times(a, h, y), F.Times(b, d, z), F.Times(F.CN1, a, e, z)));
      result.append(row);

      return solutionOrNil(result, matrix.getColumnDimension(), engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (!options[3].isAutomatic() && !validMethod(ast.arg1(), options[3], engine)) {
        return F.NIL;
      }
      if (modulusOption(options[2]) == null) {
        ast = machineSystem(ast, argSize, engine);
      }
      if (argSize == 2 && ast.arg1() instanceof SparseArrayExpr
          && modulusOption(options[2]) == null) {
        // a numerical sparse system is solved without the dense matrix
        boolean[] declined = {false};
        IExpr sparse =
            sparseNumericSolve((SparseArrayExpr) ast.arg1(), ast.arg2(), declined, engine);
        if (sparse.isPresent()) {
          return sparse;
        }
        if (declined[0] && ((SparseArrayExpr) ast.arg1()).getDimension()[0] > MAX_DENSE_FALLBACK) {
          // the dense path would build the whole matrix: no value rather than no answer at all
          return Errors.printMessage(ast.topHead(), "error",
              F.list(F.$str("The sparse system was not solved by the sparse solvers.")), engine);
        }
      }
      final int[] matrixDims = ast.arg1().isMatrix();
      if (matrixDims == null && ast.arg1().isList()) {
        // Argument `1` at position `2` is not a non-empty rectangular matrix.
        return Errors.printPositionMessage(ast.topHead(), "matrix", ast, 1, engine);
      }
      if (argSize == 2 && ast.arg2().isVector() < 0 && ast.arg2().isMatrix(false) == null) {
        // a right-hand side which is no vector or matrix leaves nothing to solve: the call stays
        // as it is, without decomposing (or densifying) the matrix first
        return F.NIL;
      }
      if (matrixDims != null) {
        IInteger modulus = modulusOption(options[2]);
        if (modulus != null) {
          if (argSize < 2) {
            return modularLinearSolveFunction(ast, matrixDims, modulus, engine);
          }
          return linearSolveModulus(ast.arg1(), ast.arg2(), matrixDims, modulus, engine);
        }
        Predicate<IExpr> zeroChecker = buildZeroChecker(ast, options, engine);
        if (argSize == 2 && matrixDims[0] == matrixDims[1] && matrixDims[0] > 3
            && zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest
            && ast.arg2().isVector() == matrixDims[0]) {
          if (ast.arg1() instanceof SparseArrayExpr) {
            final IExpr[] solution = SparseExactElimination.solve((SparseArrayExpr) ast.arg1(),
                Convert.list2Vector(ast.arg2()).toArray(), engine);
            if (solution != null) {
              return F.List(solution);
            }
          }
          IExpr exact = exactRationalSolve(ast.arg1(), ast.arg2());
          if (exact.isPresent()) {
            return exact;
          }
          exact = cramerSolve(ast.arg1(), ast.arg2(), zeroChecker, engine);
          if (exact.isPresent()) {
            return exact;
          }
        }
        boolean togetherMode = engine.isTogetherMode();
        engine.setTogetherMode(true);
        try {
          LinearSolveFunctionExpr<IExpr> lsf = null;
          IExpr temp = createLinearSolveFunction(ast, argSize, matrixDims, zeroChecker, engine);
          if (temp instanceof LinearSolveFunctionExpr) {
            lsf = (LinearSolveFunctionExpr<IExpr>) temp;
          }
          if (argSize == 1) { // LinearSolve(matrix) — return the solve function object
            return temp;
          }
          if (lsf != null) {
            return linearSolve(lsf, ast.arg2(), ast, engine);
          }
        } catch (final RuntimeException e) {
          // a time limit ends the solve, it isn't a failure of this path
          Errors.rethrowsInterruptException(e);
          // fall through to general path below
        } finally {
          engine.setTogetherMode(togetherMode);
        }
        try {
          final FieldMatrix<IExpr> matrix = Convert.list2Matrix(ast.arg1());
          if (argSize >= 2 && ast.arg2().isVector() >= 0) {
            final FieldVector<IExpr> vector = Convert.list2Vector(ast.arg2());
            if (matrix != null && vector != null) {
              if (matrixDims[0] > matrixDims[1]) {
                // overdetermined system; the number of equations must match the number of rows
                if (vector.getDimension() == matrix.getRowDimension()) {
                  return underdeterminedSystem(matrix, vector, engine);
                }
                return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
              }
              if (vector.getDimension() != matrix.getRowDimension()) {
                return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
              }
              if (matrixDims[0] == 1 && matrixDims[1] >= 1) {
                IExpr temp = eval1x1Matrix(matrix, vector, engine);
                if (temp.isPresent())
                  return temp;
                return underdeterminedSystem(matrix, vector, engine);
              }
              if (matrixDims[0] == 2 && matrixDims[1] == 2) {
                IExpr temp = eval2x2Matrix(matrix, vector, engine);
                if (temp.isPresent())
                  return temp;
                return underdeterminedSystem(matrix, vector, engine);
              }
              if (matrixDims[0] == 3 && matrixDims[1] == 3) {
                IExpr temp = eval3x3Matrix(matrix, vector, engine);
                if (temp.isPresent())
                  return temp;
                return underdeterminedSystem(matrix, vector, engine);
              }
              if (matrixDims[0] != matrixDims[1]) {
                return underdeterminedSystem(matrix, vector, engine);
              }
              FieldDecompositionSolver<IExpr> solver = PivotedLU.of(matrix, zeroChecker);
              if (solver.isNonSingular()) {
                FieldVector<IExpr> resultVector = solver.solve(vector);
                for (int i = 0; i < resultVector.getDimension(); i++) {
                  if (resultVector.getEntry(i).isIndeterminate()
                      || resultVector.getEntry(i).isDirectedInfinity()) {
                    return underdeterminedSystem(matrix, vector, engine);
                  }
                }
                return Convert.vector2List(resultVector);
              } else {
                return underdeterminedSystem(matrix, vector, engine);
              }
            }
          }
        } catch (LimitException le) {
          throw le;
        } catch (final RuntimeException e) {
          Errors.rethrowsInterruptException(e);
          return Errors.printMessage(ast.topHead(), e, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // Method is accepted and ignored: every system is solved the same way
      setOptions(newSymbol, new IBuiltInSymbol[] {S.ZeroTest, S.Tolerance, S.Modulus, S.Method},
          new IExpr[] {S.Automatic, S.Automatic, F.C0, S.Automatic});
    }


    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    /**
     * For a underdetermined system, return one of the possible solutions through a row reduced
     * matrix, where the free variables are <code>0</code>. A system with inexact numbers gets the
     * solution of minimal norm instead.
     *
     * @param matrix
     * @param vector
     * @param engine
     * @return {@link F#NIL} if the system has no solution
     */
    private @AllowNIL IExpr underdeterminedSystem(final FieldMatrix<IExpr> matrix, FieldVector<IExpr> vector,
        EvalEngine engine) {
      FieldMatrix<IExpr> augmentedMatrix = Convert.augmentedFieldMatrix(matrix, vector);
      if (augmentedMatrix != null) {
        IAST solution = LinearAlgebra.rowReduced2List(augmentedMatrix, true, engine);
        if (solution.isNIL()) {
          // Linear equation encountered that has no solution.
          return Errors.printMessage(S.LinearSolve, "nosol", F.CEmptyList, engine);
        }
        if (isInexactNumberMatrix(augmentedMatrix)) {
          IExpr leastSquares = leastSquaresSolution(matrix, vector);
          if (leastSquares.isPresent()) {
            return leastSquares;
          }
          IExpr minimalNorm =
              engine.evalQuiet(LinearAlgebraUtil.dotTogether(engine,
                  F.unaryAST1(S.PseudoInverse, Convert.matrix2List(matrix)),
                  Convert.vector2List(vector)));
          if (minimalNorm.isList() && minimalNorm.argSize() == solution.argSize()) {
            return minimalNorm;
          }
        }
        return solution;
      }
      return F.NIL;
    }

    /**
     * The solution of a consistent real machine system with more equations than unknowns and
     * independent columns by the QR decomposition.
     *
     * @return {@link F#NIL} if the method can't be used
     */
    private static @AllowNIL IExpr leastSquaresSolution(FieldMatrix<IExpr> matrix,
        FieldVector<IExpr> vector) {
      if (matrix.getRowDimension() > matrix.getColumnDimension()) {
        RealMatrix realMatrix = Convert.matrix2List(matrix).toRealMatrix();
        double[] values = Convert.vector2List(vector).toDoubleVector();
        if (realMatrix != null && values != null) {
          DecompositionSolver solver =
              new org.hipparchus.linear.QRDecomposition(realMatrix, Config.DOUBLE_TOLERANCE)
                  .getSolver();
          if (solver.isNonSingular()) {
            return Convert.realVectors2List(solver.solve(MatrixUtils.createRealVector(values)));
          }
        }
      }
      return F.NIL;
    }

    /** <code>true</code> if every entry is a number and at least one is inexact. */
    private static boolean isInexactNumberMatrix(FieldMatrix<IExpr> matrix) {
      boolean inexact = false;
      for (int i = 0; i < matrix.getRowDimension(); i++) {
        for (int j = 0; j < matrix.getColumnDimension(); j++) {
          final IExpr entry = matrix.getEntry(i, j);
          if (!entry.isNumber()) {
            return false;
          }
          inexact |= entry.isInexactNumber();
        }
      }
      return inexact;
    }
  }


  private static class LinearSolveFunction extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() instanceof LinearSolveFunctionExpr && ast.isAST1()) {
        LinearSolveFunctionExpr<?> lsf = (LinearSolveFunctionExpr<?>) ast.head();
        IExpr arg1 = ast.arg1();
        IExpr solution = linearSolve(lsf, arg1, ast, engine);
        if (solution.isPresent() && lsf.isExact()
            && !(lsf.toData() instanceof LinearSolve.ModularSolver)
            && !arg1.isFree(x -> x.isInexactNumber(), false)) {
          // The factorized exact matrix may generate an incorrect result for an inexact right-hand
          // side.
          Errors.printMessage(S.LinearSolve, "exanexb", F.CEmptyList, engine);
        }
        return solution;
      }
      return F.NIL;
    }
  }


  /**
   * The diagonal offset <code>k</code> of <code>Lower/UpperTriangularize(m, k)</code>. An integer
   * beyond the int range keeps all or no elements, like the largest offset of its sign.
   *
   * @return {@link Config#INVALID_INT} (after a message) if it is no integer
   */
  private static int triangularizeOffset(IAST ast, EvalEngine engine) {
    IExpr arg2 = ast.arg2();
    if (arg2.isInteger() && arg2.toIntDefault() == Integer.MIN_VALUE) {
      return arg2.isNegative() ? -Integer.MAX_VALUE + 1 : Integer.MAX_VALUE - 1;
    }
    return Validate.checkIntType(ast, 2, Config.INVALID_INT);
  }

  /**
   * <code>LowerTriangularize(m, k)</code> or <code>UpperTriangularize(m, k)</code>: the matrix with
   * the elements above (below) the <code>k</code>-th diagonal set to 0.
   *
   * @param lower <code>true</code> for <code>LowerTriangularize</code>
   */
  private static @AllowNIL IExpr triangularize(final IAST ast, EvalEngine engine, boolean lower) {
    int[] dim = ast.arg1().isMatrix(false);
    if (dim == null) {
      // Argument `1` at position `2` is not a non-empty rectangular matrix.
      return Errors.printPositionMessage(ast.topHead(), "matrix", ast, 1, engine);
    }
    final int k;
    if (ast.size() == 3) {
      k = triangularizeOffset(ast, engine);
      if (k == Config.INVALID_INT) {
        return F.NIL;
      }
    } else {
      k = 0;
    }
    int m = dim[0];
    int n = dim[1];
    if (ast.arg1() instanceof SparseArrayExpr) {
      return ((SparseArrayExpr) ast.arg1()).selectMatrixPositions(
          (i, j) -> lower ? i >= (long) j - k : i <= (long) j - k);
    }
    FieldMatrix<IExpr> matrix = Convert.list2Matrix(ast.arg1());
    // in long arithmetic: j - k overflows for an offset near the int range
    if (lower) {
      return F.matrix((i, j) -> i >= (long) j - k ? matrix.getEntry(i, j) : F.C0, m, n);
    }
    return F.matrix((i, j) -> i <= (long) j - k ? matrix.getEntry(i, j) : F.C0, m, n);
  }

  private static class LowerTriangularize extends AbstractMatrixGenerator {

    @Override
    protected IExpr generate(final IAST ast, EvalEngine engine) {
      return triangularize(ast, engine, true);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * LUDecomposition(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculate the LUP-decomposition of a square <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/LU_decomposition">Wikipedia - LU decomposition</a>
   * <li><a href=
   * "http://commons.apache.org/proper/commons-math/apidocs/org/apache/commons/math3/linear/FieldLUDecomposition.html">Commons
   * Math - Class FieldLUDecomposition</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt;&gt; LUDecomposition[{{1, 2, 3}, {3, 4, 11}, {13, 7, 8}}]
   * {{{1,0,0},
   *   {3,1,0},
   *   {13,19/2,1}},
   *  {{1,2,3},
   *   {0,-2,2},
   *   {0,0,-50}},{1,2,3}}
   * </pre>
   */
  private static class LUDecomposition extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      FieldMatrix<IExpr> matrix;
      boolean togetherMode = engine.isTogetherMode();
      try {
        engine.setTogetherMode(true);
        int[] dim = ast.arg1().isMatrix();
        if (dim != null && dim[0] > 0 && dim[1] > 0) {
          if (dim[0] != dim[1]) {
            if (ast.isAST1() && ast.arg1().isFree(x -> x.isInexactNumber(), false)) {
              return rectangularLU((IAST) ast.arg1(), dim[0], dim[1], engine);
            }
            // Argument `1` at position `2` is not a non-empty square matrix.
            return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
          }
          matrix = Convert.list2Matrix(ast.arg1());
          if (matrix != null) {
            final FieldLUDecomposition<IExpr> lu = new FieldLUDecomposition<IExpr>(matrix,
                AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST, false);
            final FieldMatrix<IExpr> lMatrix = lu.getL();
            final FieldMatrix<IExpr> uMatrix = lu.getU();
            final int[] iArr = lu.getPivot();
            int size = iArr.length;
            final IASTAppendable iList = F.ListAlloc(size);
            // +1 because in Symja the offset is +1 compared to java arrays
            iList.appendArgs(0, size, i -> F.ZZ(iArr[i] + 1));
            IASTAppendable m1 = Convert.matrix2List(lMatrix);
            if (m1.isPresent()) {
              IASTAppendable m2 = Convert.matrix2List(uMatrix);
              if (m2.isPresent()) {
                return F.list(m1, m2, iList);
              }
            }
          }
        }
      } catch (IndexOutOfBoundsException | ClassCastException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }
      return F.NIL;
    }

    /**
     * The decomposition <code>{l, u, p, 0}</code> of an exact <code>rows x cols</code> matrix
     * <code>m</code> which isn't square: the unit lower triangular <code>rows x rows</code> matrix
     * <code>l</code>, the row echelon matrix <code>u</code> with the shape of <code>m</code> and
     * the permutation matrix <code>p</code> with <code>l.u == p.m</code>. The pivot of a column is
     * its first non-zero entry.
     */
    private static IExpr rectangularLU(IAST m, int rows, int cols, EvalEngine engine) {
      IExpr[][] u = new IExpr[rows][cols];
      IExpr[][] l = new IExpr[rows][rows];
      int[] perm = new int[rows];
      for (int i = 0; i < rows; i++) {
        perm[i] = i;
        IAST row = (IAST) m.get(i + 1);
        for (int j = 0; j < cols; j++) {
          u[i][j] = row.get(j + 1);
        }
        for (int j = 0; j < rows; j++) {
          l[i][j] = i == j ? F.C1 : F.C0;
        }
      }
      int r = 0;
      for (int c = 0; c < cols && r < rows; c++) {
        engine.checkTimeLimit();
        int pivot = -1;
        for (int i = r; i < rows; i++) {
          if (!u[i][c].isPossibleZero(true)) {
            pivot = i;
            break;
          }
        }
        if (pivot < 0) {
          continue;
        }
        if (pivot != r) {
          IExpr[] tempRow = u[pivot];
          u[pivot] = u[r];
          u[r] = tempRow;
          int tempIndex = perm[pivot];
          perm[pivot] = perm[r];
          perm[r] = tempIndex;
          for (int j = 0; j < r; j++) {
            IExpr temp = l[pivot][j];
            l[pivot][j] = l[r][j];
            l[r][j] = temp;
          }
        }
        for (int i = r + 1; i < rows; i++) {
          if (u[i][c].isPossibleZero(true)) {
            u[i][c] = F.C0;
            continue;
          }
          IExpr factor = engine.evaluate(F.Together(F.Divide(u[i][c], u[r][c])));
          l[i][r] = factor;
          u[i][c] = F.C0;
          for (int j = c + 1; j < cols; j++) {
            u[i][j] = engine.evaluate(F.Together(F.Subtract(u[i][j], F.Times(factor, u[r][j]))));
          }
        }
        r++;
      }
      IASTAppendable p = F.ListAlloc(rows);
      for (int i = 0; i < rows; i++) {
        final int column = perm[i];
        p.append(F.mapRange(0, rows, j -> j == column ? F.C1 : F.C0));
      }
      IAST lMatrix = F.mapRange(0, rows, i -> F.List(l[i]));
      IAST uMatrix = F.mapRange(0, rows, i -> F.List(u[i]));
      return F.List(lMatrix, uMatrix, p, F.C0);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
    }
  }


  /**
   *
   *
   * <pre>
   * MatrixMinimalPolynomial(matrix, var)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the matrix minimal polynomial of a <code>matrix</code> for the variable <code>var
   * </code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Minimal_polynomial_(linear_algebra)">Wikipedia -
   * Minimal polynomial (linear algebra)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MatrixMinimalPolynomial({{1, -1, -1}, {1, -2, 1}, {0, 1, -3}}, x)
   * -1+x+4*x^2+x^3
   * </pre>
   */
  private static class MatrixMinimalPolynomial extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] dimensions = ast.arg1().isMatrix(false);
      if (dimensions != null && dimensions[0] == dimensions[1] && dimensions[0] > 0) {
        // a matrix with square dimensions
        IExpr matrix = ast.arg1().normal(false);
        IExpr variable = ast.arg2();
        if (!variable.isVariable()) {
          // `1` is not a valid variable.
          return Errors.printMessage(ast.topHead(), "ivar", F.list(variable), engine);
        }
        ISymbol i = F.Dummy("i"); // new Symbol("§i", Context.SYSTEM);
        int n = 1;
        IAST mnm = (IAST) engine
            .evaluate(F.list(F.Flatten(diagonalMatrix(new IExpr[] {F.C0, F.C1}, dimensions[0]))));
        if (!(mnm instanceof IASTAppendable)) {
          mnm = mnm.copyAppendable(2);
        }
        IAST qu = F.CEmptyList;
        while (qu.isEmpty()) {
          engine.checkTimeLimit();
          ((IASTAppendable) mnm).append(engine.evaluate(F.Flatten(F.MatrixPower(matrix, F.ZZ(n)))));
          // the powers of the matrix may have very different sizes
          qu = (IAST) pivotNullSpace(F.Transpose(mnm), engine);
          n++;
        }
        return LinearAlgebraUtil.dotTogether(engine, qu.arg1(),
            F.Table(F.Power(variable, i), F.list(i, F.C0, F.ZZ(--n))));
      }
      // Argument `1` at position `2` is not a non-empty square matrix.
      return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }


  /**
   *
   *
   * <pre>
   * MatrixPower(matrix, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the <code>n</code>th power of a <code>matrix</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MatrixPower({{1, 2}, {1, 1}}, 10)
   * {{3363,4756},
   *  {2378,3363}}
   *
   * &gt;&gt; MatrixPower({{1, 2}, {2, 5}}, -3)
   * {{169,-70},
   *  {-70,29}}
   * </pre>
   *
   * <p>
   * Argument {{1, 0}, {0}} at position 1 is not a non-empty rectangular matrix.
   *
   * <pre>
   * &gt;&gt; MatrixPower({{1, 0}, {0}}, 2)
   * MatrixPower({{1, 0}, {0}}, 2)
   * </pre>
   */
  public static class MatrixPower extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      FieldMatrix<IExpr> matrix;
      FieldMatrix<IExpr> resultMatrix;
      boolean togetherMode = engine.isTogetherMode();
      try {
        engine.setTogetherMode(true);
        final IExpr arg1 = ast.arg1();
        final IExpr arg2 = ast.arg2();
        if (SymbolicArrayUtil.isArrayValued(arg1)) {
          return ast.isAST3() ? F.NIL
              : SymbolicArrayFunctions.matrixPowerSymbolic(arg1, arg2, engine);
        }
        int[] dimensions = arg1.isMatrix(false);
        if (dimensions != null && dimensions[1] > 0 && dimensions[0] > 0) {
          matrix = Convert.list2Matrix(arg1);
          if (matrix == null) {
            return F.NIL;
          }

          if (arg2.isInteger()) {
            if (dimensions[0] != dimensions[1]) {
              // Argument `1` at position `2` is not a non-empty square matrix.
              return Errors.printMessage(ast.topHead(), "matsq", F.list(arg1, F.C1), engine);
            }
            if (!arg2.isPositive() && isSingular(arg1, dimensions[0], engine)) {
              // a power <= 0 needs the inverse: Matrix `1` is singular.
              return Errors.printMessage(S.MatrixPower, "sing", F.list(arg1), engine);
            }
          }
          int p = arg2.toMachineInt();
          if (F.isNotPresent(p)) {
            if (arg2.isInteger() && !ast.isAST3()) {
              return integerMatrixPower(matrix, ((IInteger) arg2).toBigNumerator(), ast, engine);
            }
            return matrixPowerFunction(ast, dimensions, engine);
          }
          if (ast.isAST3()) {
            return matrixPowerApply(matrix, p, ast, engine);
          }
          if (p == 1) {
            if (arg1.isList()) {
              ((IAST) arg1).addFlag(Flag.IS_MATRIX);
            }
            return arg1;
          }
          if (p == 0 && arg1.isSparseArray()) {
            return SparseArrayExpr.diagonalMatrix(i -> F.C1, dimensions[0], 0, dimensions[0],
                dimensions[1]);
          }
          if (p == 0) {
            resultMatrix = new BlockFieldMatrix<IExpr>(F.EXPR_FIELD, matrix.getRowDimension(),
                matrix.getColumnDimension());
            int min = matrix.getRowDimension();
            if (min > matrix.getColumnDimension()) {
              min = matrix.getColumnDimension();
            }
            for (int i = 0; i < min; i++) {
              resultMatrix.setEntry(i, i, F.C1);
            }

            return Convert.matrix2List(resultMatrix);
          }
          return integerMatrixPower(matrix, BigInteger.valueOf(p), ast, engine);
        }
        return F.NIL;
      } catch (final RuntimeException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }
    }

    /** The time for the rank of a symbolic matrix, after which it is taken as regular. */
    private static final long SINGULAR_MILLIS = 300L;

    /**
     * Test if the square matrix of dimension <code>n</code> is singular: a matrix of numbers by its
     * number of pivots, so that <code>{{1.*^10,0},{0,1.*^-10}}</code> is regular. The rank of a
     * symbolic matrix is tried within a short time only.
     */
    private static boolean isSingular(final IExpr matrix, final int n, EvalEngine engine) {
      final int r = matrix.isNumericFunction(true) ? pivotRank(matrix, engine)
          : TimeLimits.evaluateOrNil(F.MatrixRank(matrix), SINGULAR_MILLIS).toIntDefault();
      return r >= 0 && r < n;
    }

    /**
     * The integer power of a square matrix by repeated squaring, a negative power through the
     * inverse.
     */
    private static @AllowNIL IExpr integerMatrixPower(FieldMatrix<IExpr> matrix,
        BigInteger exponent, final IAST ast, EvalEngine engine) {
      if (matrix.getRowDimension() != matrix.getColumnDimension()) {
        // Argument `1` at position `2` is not a non-empty square matrix.
        return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
      }
      if (exponent.signum() < 0) {
        matrix = inverseMatrix(matrix,
            x -> x.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE));
        if (matrix == null) {
          return F.NIL;
        }
        exponent = exponent.negate();
      }
      FieldMatrix<IExpr> result = null;
      FieldMatrix<IExpr> square = matrix;
      for (int bit = 0, bits = exponent.bitLength(); bit < bits; bit++) {
        if (exponent.testBit(bit)) {
          result = result == null ? square : result.multiply(square);
        }
        if (bit + 1 < bits) {
          engine.checkTimeLimit();
          square = square.multiply(square);
        }
      }
      return Convert.matrix2Expr(result);
    }

    /**
     * <code>MatrixPower(m, p)</code> or <code>MatrixPower(m, p, v)</code> for a symbolic or
     * non-integer exponent <code>p</code>: the power function <code>#^p&amp;</code> applied to the
     * square matrix <code>m</code> through its eigen or Jordan decomposition.
     */
    private static @AllowNIL IExpr matrixPowerFunction(final IAST ast, int[] dimensions, EvalEngine engine) {
      final IExpr exponent = ast.arg2();
      if (dimensions[0] != dimensions[1] || exponent.isInteger() || exponent.isList()
          || exponent.isInterval() || exponent.isString()) {
        return F.NIL;
      }
      IExpr power = engine.evaluate(F.MatrixFunction(F.Function(F.Power(F.Slot1, exponent)), //
          ast.arg1()));
      if (!power.isList()) {
        return F.NIL;
      }
      if (ast.isAST3()) {
        return LinearAlgebraUtil.dotTogether(engine, power, ast.arg3());
      }
      return power;
    }

    /**
     * <code>MatrixPower(m, p, v)</code>: the <code>p</code>-th power of the square matrix
     * <code>m</code> applied to the vector <code>v</code>, by <code>|p|</code> matrix-vector
     * products instead of matrix products.
     */
    private static @AllowNIL IExpr matrixPowerApply(FieldMatrix<IExpr> matrix, int p, final IAST ast,
        EvalEngine engine) {
      if (matrix.getRowDimension() != matrix.getColumnDimension()) {
        // Argument `1` at position `2` is not a non-empty square matrix.
        return Errors.printPositionMessage(ast.topHead(), "matsq", ast, 1, engine);
      }
      final IExpr arg3 = ast.arg3();
      if (arg3.isMatrix(false) != null) {
        IExpr power = engine.evaluate(F.MatrixPower(ast.arg1(), ast.arg2()));
        return power.isList() ? LinearAlgebraUtil.dotTogether(engine, power, arg3) : F.NIL;
      }
      FieldVector<IExpr> vector = Convert.list2Vector(arg3);
      if (vector == null || vector.getDimension() != matrix.getColumnDimension()) {
        return F.NIL;
      }
      if (p < 0) {
        matrix =
            inverseMatrix(matrix, x -> x.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE));
        if (matrix == null) {
          return F.NIL;
        }
        p = -p;
      }
      // repeated squaring: the vector picks up the squares of the set bits of p
      while (p > 0) {
        engine.checkTimeLimit();
        if ((p & 1) != 0) {
          vector = matrix.operate(vector);
        }
        p >>= 1;
        if (p > 0) {
          matrix = matrix.multiply(matrix);
        }
      }
      return Convert.vector2List(vector);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   *
   *
   * <pre>
   * MatrixRank(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the rank of <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Rank_%28linear_algebra%29">Wikipedia - Rank (linear
   * algebra</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MatrixRank({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})
   * 2
   * &gt;&gt; MatrixRank({{1, 1, 0}, {1, 0, 1}, {0, 1, 1}})
   * 3
   * &gt;&gt; MatrixRank({{a, b}, {3 a, 3 b}})
   * 1
   * </pre>
   *
   * <p>
   * Argument <code>{{1, 0}, {0}}</code> at position <code>1</code> is not a non-empty rectangular
   * matrix.
   *
   * <pre>
   * &gt;&gt; MatrixRank({{1, 0}, {0}})
   * MatrixRank({{1, 0}, {0}})
   * </pre>
   */
  public static class MatrixRank extends AbstractFunctionOptionEvaluator {

    /**
     * Whether a matrix of rational functions has the full rank if its variables are replaced by
     * numbers. The rank at a point isn't larger than the rank of the symbolic matrix, so that is the
     * full one too, and the elimination with growing symbolic fractions isn't needed.
     *
     * @return <code>false</code> if the matrix has other entries, no variables, or a smaller rank at
     *         the point, which decides nothing
     */
    private static boolean hasFullRankAtPoint(IAST matrix, EvalEngine engine) {
      final int size = Math.min(matrix.argSize(), ((IAST) matrix.arg1()).argSize());
      if (size < 3) {
        return false;
      }
      IAST variables = new VariablesSet(matrix).getVarList();
      if (variables.isEmptyList() || !variables.forAll(x -> x.isVariable())
          || !matrix.forAll(row -> ((IAST) row).forAll(x -> isRationalFunction(x)))) {
        return false;
      }
      IASTAppendable rules = F.ListAlloc(variables.argSize());
      int value = 101;
      for (IExpr variable : variables) {
        rules.append(F.Rule(variable, F.ZZ(value)));
        value = 7 * value + 30;
        if (value > 100_000_000) {
          return false;
        }
      }
      IExpr numbers = engine.evalQuiet(F.ReplaceAll(matrix, rules));
      if (!numbers.isList()
          || !((IAST) numbers).forAll(row -> row.isList() && ((IAST) row).forAll(IExpr::isRational))) {
        return false;
      }
      IInteger rank = matrixRank((IAST) numbers, IExpr::isZero);
      return rank != null && rank.equalsInt(size);
    }

    /**
     * The rank of a matrix with inexact numbers: the number of its singular values which aren't zero
     * and not smaller than <code>tolerance</code> times the largest one. An exact matrix has an
     * exact rank, which no tolerance changes.
     *
     * @param tolerance the option <code>Tolerance</code>, by default the one of the precision of the
     *        numbers
     * @return <code>-1</code> if the matrix is exact or has entries which aren't finite numbers
     */
    private static int numericRank(IAST matrix, IExpr tolerance, EvalEngine engine) {
      double limit = -1.0;
      if (tolerance != S.Automatic) {
        final IExpr value = engine.evaluate(F.N(tolerance));
        if (!value.isReal() || value.isNegative()) {
          return -1;
        }
        limit = value.evalf();
      }
      final IAST precise = ApfloatMatrices.singularValues(matrix, false);
      if (precise.isPresent()) {
        final IExpr cut = limit >= 0.0 ? F.num(limit)
            : singularValueCut(ApfloatMatrices.precision(matrix));
        final IExpr smallest = engine.evaluate(F.Times(precise.arg1(), cut));
        return precise.count(s -> !s.isZero() && engine.evalTrue(F.GreaterEqual(s, smallest)));
      }
      final double[][] numbers = machineNumbers(matrix, engine);
      if (numbers == null) {
        return -1;
      }
      final double[] values = new org.hipparchus.linear.SingularValueDecomposition(
          MatrixUtils.createRealMatrix(numbers)).getSingularValues();
      final double cut = (limit >= 0.0 ? limit : MACHINE_RANK_TOLERANCE) * values[0];
      int rank = 0;
      while (rank < values.length && values[rank] > 0.0 && values[rank] >= cut) {
        rank++;
      }
      // a complex matrix has every singular value twice in the real one
      return numbers.length == matrix.argSize() ? rank : (rank + 1) / 2;
    }

    /**
     * The entries of a matrix with a machine number, divided by the largest one, so that no square
     * overflows. A complex matrix <code>B+I*C</code> is <code>{{B,-C},{C,B}}</code>.
     *
     * @return <code>null</code> if the matrix has no machine number, or an entry isn't a finite
     *         number
     */
    private static double[][] machineNumbers(IAST matrix, EvalEngine engine) {
      if (!matrix.exists(row -> ((IAST) row).exists(x -> x.isMachineNumber()))) {
        return null;
      }
      final IExpr numbers = matrix.forAll(row -> ((IAST) row).forAll(IExpr::isNumber)) ? matrix
          : engine.evalN(matrix);
      if (!numbers.isList()
          || !((IAST) numbers).forAll(row -> row.isList() && ((IAST) row).forAll(IExpr::isNumber))) {
        return null;
      }
      final double[][] result = SingularValueList.realEmbedding((IAST) numbers);
      if (result == null) {
        return null;
      }
      final int rows = matrix.argSize();
      final int columns = matrix.arg1().argSize();
      double largest = 0.0;
      boolean real = true;
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < 2 * columns; j++) {
          largest = Math.max(largest, Math.abs(result[i][j]));
          real &= j < columns || result[i][j] == 0.0;
        }
      }
      final double[][] scaled = new double[real ? rows : 2 * rows][real ? columns : 2 * columns];
      for (int i = 0; i < scaled.length; i++) {
        for (int j = 0; j < scaled[i].length; j++) {
          scaled[i][j] = largest == 0.0 ? 0.0 : result[i][j] / largest;
        }
      }
      return scaled;
    }

    /** Sums, products and integer powers of rational numbers and variables. */
    private static boolean isRationalFunction(IExpr expr) {
      if (expr.isPlus() || expr.isTimes()) {
        return ((IAST) expr).forAll(x -> isRationalFunction(x));
      }
      if (expr.isPower()) {
        return expr.exponent().isInteger() && isRationalFunction(expr.base());
      }
      return expr.isRational() || expr.isVariable();
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      try {
        IExpr arg1 = engine.evaluate(ast.arg1());
        if (arg1.isMatrix() != null) {
          IAST normal = (IAST) arg1.normal(false);
          IInteger modulus = modulusOption(options[2]);
          if (modulus != null) {
            IInteger[][] m = modularMatrix(normal, modulus);
            if (m == null) {
              return F.NIL;
            }
            int[] pivotColumns = modularRowReduce(m, modulus);
            if (pivotColumns == null) {
              return modularFailed(S.MatrixRank, normal, modulus, engine);
            }
            return F.ZZ(pivotColumns.length);
          }
          if (!normal.isFree(S.Indeterminate, false)) {
            // Input matrix contains an indeterminate entry.
            return Errors.printMessage(S.MatrixRank, "mindet", F.CEmptyList, engine);
          }
          if (options[1] != S.Automatic) {
            final IExpr tolerance = engine.evaluate(F.N(options[1]));
            if (!tolerance.isReal() || tolerance.isNegative()) {
              // The value of the option `1` is not a non-negative real number or Automatic.
              return Errors.printMessage(S.MatrixRank, "tol",
                  F.list(F.Rule(S.Tolerance, options[1])), engine);
            }
          }
          if (options[0] == S.Automatic && options[1] == S.Automatic
              && hasFullRankAtPoint(normal, engine)) {
            return F.ZZ(Math.min(normal.argSize(), ((IAST) normal.arg1()).argSize()));
          }
          if (options[0] == S.Automatic) {
            final int numericRank = numericRank(normal, options[1], engine);
            if (numericRank >= 0) {
              return F.ZZ(numericRank);
            }
          }
          // the zero test depends on the numbers of the evaluated matrix
          Predicate<IExpr> zeroChecker =
              buildZeroChecker(ast.setAtCopy(1, normal), options, engine);
          IInteger rank = matrixRank(normal, zeroChecker);
          if (rank != null) {
            return rank;
          }
        }
      } catch (final ClassCastException | IndexOutOfBoundsException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, new IBuiltInSymbol[] {S.ZeroTest, S.Tolerance, S.Modulus},
          new IExpr[] {S.Automatic, S.Automatic, F.C0});
    }
  }


  public static class Minors extends AbstractFunctionEvaluator {

    /**
     * Create a particular minor matrix with size <code>minorSize</code> from the
     * <code>(rowIndeces, columnIndeces)</code> combination.
     * 
     * @param matrix the given matrix
     * @param minorSize minor matrix has size <code>(minorSize, minorSize)</code>
     * @param function the {@link S#Det} or user-defined function
     * @param rowIndeces the row indeces which should be selected
     * @param columnIndeces the column indeces which should be selected
     * @return
     */
    private static IExpr createDetMinor(IAST matrix, int minorSize, IExpr function,
        int[] rowIndeces, int[] columnIndeces) {
      IASTAppendable minor = F.ListAlloc(minorSize + 1);
      for (int minorIndex = 0; minorIndex < minorSize; minorIndex++) {
        IAST matrixRow = (IAST) matrix.get(rowIndeces[minorIndex] + 1);
        minor.append(matrixRow.getItems(columnIndeces, minorSize, 1));
      }
      return F.unaryAST1(function, minor);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int[] dims = arg1.isMatrix();
      if (dims != null) {
        int minimumSize = dims[0] < dims[1] ? //
            dims[0] : dims[0] == dims[1] ? //
                dims[0] - 1 : //
                dims[1];
        int minorSize = minimumSize;
        if (ast.argSize() >= 2) {
          int intValue = ast.arg2().toIntDefault();
          if (intValue == Integer.MIN_VALUE) {
            return F.NIL;
          }
          if (intValue < 0) {
            // there are no minors of a negative order
            return F.CEmptyList;
          }
          minorSize = intValue;
          if (minorSize <= 0) {
            return F.List(F.List(F.C1));
          }
          if (minorSize > dims[0] || minorSize > dims[1]) {
            return F.CEmptyList;
          }
        }
        if (dims[0] != dims[1]) {
          if (dims[1] == 0) {
            return F.CEmptyList;
          }
        }
        if (ast.isAST1() && dims[1] == 1) {
          return F.List(F.List(F.C1));
        }
        IExpr function = S.Det;
        if (ast.argSize() == 3) {
          function = ast.arg3();
        }
        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }
        IAST matrix = (IAST) arg1;
        long numberOfResultRows = LongMath.binomial(dims[0], minorSize);
        if (numberOfResultRows > Integer.MAX_VALUE || Config.MAX_AST_SIZE < numberOfResultRows) {
          throw new ASTElementLimitExceeded(numberOfResultRows);
        }
        long numberOfResultColumns = LongMath.binomial(dims[1], minorSize);
        if (numberOfResultColumns > Integer.MAX_VALUE
            || Config.MAX_AST_SIZE < numberOfResultColumns) {
          throw new ASTElementLimitExceeded(numberOfResultColumns);
        }
        IASTAppendable resultMatrix = F.ListAlloc((int) numberOfResultRows);
        for (int i = 0; i < numberOfResultRows; i++) {
          resultMatrix.append(F.ListAlloc((int) numberOfResultColumns));
        }

        Iterator<int[]> columnsIterator = new KSubsetsIterable(dims[1], minorSize).iterator();
        for (int columnIndex = 0; columnIndex < numberOfResultColumns; columnIndex++) {
          int[] columnIndeces = columnsIterator.next();

          Iterator<int[]> rowsIterator = new KSubsetsIterable(dims[0], minorSize).iterator();
          for (int rowIndex = 0; rowIndex < numberOfResultRows; rowIndex++) {
            int[] rowIndeces = rowsIterator.next();

            IASTAppendable resultRow = (IASTAppendable) resultMatrix.get(rowIndex + 1);
            IExpr det = createDetMinor(matrix, minorSize, function, rowIndeces, columnIndeces);
            det = engine.evaluate(det);
            resultRow.append(det);
          }
        }
        resultMatrix.addFlag(Flag.IS_MATRIX);
        return resultMatrix;
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  /**
   * 0]
   *
   * <pre>
   * Norm(m, l)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the <code>l</code>-norm of matrix <code>m</code> (currently only works for
   * vectors!).<br>
   *
   * </blockquote>
   *
   * <pre>
   * Norm(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the 2-norm of matrix <code>m</code> (currently only works for vectors!).<br>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Norm({1, 2, 3, 4}, 2)
   * Sqrt(30)
   *
   * &gt;&gt; Norm({10, 100, 200}, 1)
   * 310
   *
   * &gt;&gt; Norm({a, b, c})
   * Sqrt(Abs(a)^2+Abs(b)^2+Abs(c)^2)
   *
   * &gt;&gt; Norm({-100, 2, 3, 4}, Infinity)
   * 100
   *
   * &gt;&gt; Norm(1 + I)
   * Sqrt(2)
   * </pre>
   *
   * <p>
   * The first Norm argument should be a number, vector, or matrix.<br>
   *
   * <pre>
   * &gt;&gt; Norm({1, {2, 3}})
   * Norm({1, {2, 3}})
   *
   * &gt;&gt; Norm({x, y})
   * Sqrt(Abs(x)^2+Abs(y)^2)
   *
   * &gt;&gt; Norm({x, y}, p)
   * (Abs(x) ^ p + Abs(y) ^ p) ^ (1 / p)
   * </pre>
   *
   * <p>
   * The second argument of Norm, 0, should be a symbol, Infinity, or an integer or real number not
   * less than 1 for vector p-norms; or 1, 2, Infinity, or &ldquo;Frobenius&rdquo; for matrix
   * norms.<br>
   *
   * <pre>
   * &gt;&gt; Norm({x, y}, 0)
   * Norm({x, y}, 0)
   * </pre>
   *
   * <p>
   * The second argument of Norm, 0.5, should be a symbol, Infinity, or an integer or real number
   * not less than 1 for vector p-norms; or 1, 2, Infinity, or &ldquo;Frobenius&rdquo; for matrix
   * norms.
   *
   * <pre>
   * &gt;&gt; Norm({x, y}, 0.5)
   * Norm({x, y}, 0.5)
   *
   * &gt;&gt; Norm({})
   * Norm({})
   *
   * &gt;&gt; Norm(0)
   * 0
   * </pre>
   */
  public static class Norm extends AbstractEvaluator {

    /**
     * The 2-norm of a vector of machine numbers, scaled by the largest absolute value so that
     * tiny or huge entries neither underflow nor overflow when they are squared. Exact numeric
     * entries next to a machine number are converted.
     *
     * @return <code>F.NIL</code> if {@link #isMachineVector(IAST)} is false, an entry isn't finite
     *         or the norm is too large for a machine number
     */
    private static @AllowNIL IExpr machineVectorNorm(IAST vector) {
      if (!isMachineVector(vector)) {
        return F.NIL;
      }
      final int n = vector.argSize();
      double[] absValues = new double[n];
      double scale = 0.0;
      for (int i = 1; i <= n; i++) {
        IExpr x = vector.get(i);
        double d;
        if (x instanceof Num) {
          d = Math.abs(((Num) x).doubleValue());
        } else if (x instanceof ComplexNum) {
          d = ((ComplexNum) x).dabs();
        } else {
          d = x.evalfcNaN().norm();
        }
        if (!Double.isFinite(d)) {
          return F.NIL;
        }
        absValues[i - 1] = d;
        scale = Math.max(scale, d);
      }
      if (scale == 0.0) {
        return F.CD0;
      }
      double sum = 0.0;
      for (double d : absValues) {
        double q = d / scale;
        sum += q * q;
      }
      double norm = scale * Math.sqrt(sum);
      return Double.isFinite(norm) ? F.num(norm) : F.NIL;
    }

    /**
     * The Frobenius norm of a matrix. If the sum of the squares leaves the range of machine numbers,
     * the entries are scaled by the largest absolute value.
     */
    private static double frobeniusNorm(RealMatrix matrix) {
      final double norm = matrix.getFrobeniusNorm();
      if (norm > 1.0e-140 && norm < Double.POSITIVE_INFINITY) {
        return norm;
      }
      double max = 0.0;
      for (double[] row : matrix.getData()) {
        for (double x : row) {
          max = Math.max(max, Math.abs(x));
        }
      }
      if (max == 0.0 || !Double.isFinite(max)) {
        return norm;
      }
      double sum = 0.0;
      for (double[] row : matrix.getData()) {
        for (double x : row) {
          final double scaled = x / max;
          sum += scaled * scaled;
        }
      }
      return max * Math.sqrt(sum);
    }

    /**
     * Test if <code>vector</code> has an entry which is a machine number, and otherwise only exact
     * numeric entries. Numbers of arbitrary precision keep their precision.
     */
    private static boolean isMachineVector(IAST vector) {
      return vector.exists(x -> x instanceof Num || x instanceof ComplexNum)
          && vector.forAll(x -> x instanceof Num || x instanceof ComplexNum
              || (!x.isInexactNumber() && !x.isList() && x.isNumericFunction(true)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        // the norm of a symbolic array has no closed form; stay unevaluated without complaining
        // that the argument is not a vector or matrix
        return F.NIL;
      }
      int dim = arg1.isVector();
      if (dim > (-1)) {
        if (dim == 0) {
          // The first Norm argument should be a scalar, vector or matrix.
          return Errors.printMessage(ast.topHead(), "nvm", F.CEmptyList, engine);
        }
        if (arg1.isSparseArray()) {
          ISparseArray sparseArray = (ISparseArray) arg1;
          int[] dimension = sparseArray.getDimension();
          int size = dimension.length;
          if (size == 1) {
            ISparseArray vector = sparseArray;
            if (ast.isAST2()) {
              IExpr p = ast.arg2();
              if (p.isString("Frobenius")) {
                return evaluate(F.Norm(vector), engine);
              } else if (p.isInfinity()) {
                ISparseArray result = vector.map(x -> F.Abs(x));
                return F.Max(result);
              } else if (p.isSymbol() || p.isReal()) {
                if (p.isZero() //
                    || (p.isReal() && p.lessThan(F.C1).isTrue())) {
                  return Errors.printMessage(S.Norm, "ptype", F.List(p), engine);
                }
                ISparseArray sparseMap = vector.map(x -> F.Power(F.Abs(x), p));
                IExpr total = sparseMap.total(S.Plus);
                return F.Power(total, p.inverse());
              }
              // The second argument of Norm, `1`, should be a symbol, Infinity, or a number greater
              // equal 1 for p-norms, or \"Frobenius\" for matrix norms.
              return Errors.printMessage(S.Norm, "ptype", F.List(p), engine);
            }
            if (vector.getDefaultValue().isZero()) {
              // the stored entries; the last rule gives the default value
              IAST rules = vector.arrayRules();
              IExpr machineNorm =
                  machineVectorNorm(F.mapRange(1, rules.argSize(), i -> rules.get(i).second()));
              if (machineNorm.isPresent()) {
                return machineNorm;
              }
            }
            ISparseArray sparseMap = vector.map(x -> x.abs().sqr());
            IExpr total = sparseMap.total(S.Plus);
            return F.Sqrt(total);
          }
        }
        // arg1 = arg1.normal(false);
        if (arg1.isList()) {
          IAST vector = (IAST) arg1;
          if (ast.isAST2()) {
            IExpr p = ast.arg2();
            if (p.isString("Frobenius")) {
              return F.Norm(vector);
            } else if (p.isInfinity()) {
              return vector.map(S.Max, x -> F.Abs(x));
            } else if (p.isSymbol() || p.isReal()) {
              if (p.isZero() //
                  || (p.isReal() && p.lessThan(F.C1).isTrue())) {
                return Errors.printMessage(S.Norm, "ptype", F.List(p), engine);
              }
              return F.Power(vector.map(S.Plus, x -> F.Power(F.Abs(x), p)), p.inverse());
            }
            // The second argument of Norm, `1`, should be a symbol, Infinity, or a number greater
            // equal 1 for p-norms, or \"Frobenius\" for matrix norms.
            return Errors.printMessage(S.Norm, "ptype", F.List(p), engine);
          }
          IExpr machineNorm = machineVectorNorm(vector);
          if (machineNorm.isPresent()) {
            return machineNorm;
          }
          if (isMachineVector(vector)) {
            // too large for a machine number: Power carries the squares over to arbitrary
            // precision
            return F.Sqrt(vector.map(S.Plus, x -> F.Power(x.abs(), F.C2)));
          }
          return F.Sqrt(vector.map(S.Plus, x -> x.abs().sqr()));
        }
        return F.NIL;
      }
      final int[] dims = arg1.isMatrix(false);
      if (dims != null) {
        if (dims[1] == 0) {
          // The first Norm argument should be a scalar, vector or matrix.
          return Errors.printMessage(ast.topHead(), "nvm", F.CEmptyList, engine);
        }
        IExpr matrixNorm = F.C2; // 2 is the dafult "Spectral norm"
        if (ast.isAST2()) {
          IExpr arg2 = ast.arg2();
          if (arg2.isString("Frobenius")) {
            matrixNorm = arg2;
          } else if (arg2.isOne()) {
            matrixNorm = F.C1;
          } else if (arg2.toIntDefault() == 2) {
            // default value
          } else if (arg2.isInfinity()) {
            matrixNorm = F.CInfinity;
          } else {
            // The second argument of Norm, `1`, should be a symbol, Infinity, or a number greater
            // equal 1 for p-norms, or \"Frobenius\" for matrix norms.
            return Errors.printMessage(S.Norm, "ptype", F.List(arg2));
          }
        }
        if (matrixNorm != F.C2 && arg1 instanceof SparseArrayExpr
            && ((SparseArrayExpr) arg1).getDefaultValue().isZero()) {
          return sparseMatrixNorm((SparseArrayExpr) arg1, matrixNorm, engine);
        }
        final boolean arbitraryPrecision = ApfloatMatrices.precision(arg1) > 0;
        if (arbitraryPrecision) {
          // the precision of the entries, not machine precision
          if (matrixNorm.isString("Frobenius")) {
            return F.Norm(F.Flatten(arg1));
          }
          if (matrixNorm == F.C2) {
            IExpr largest = ApfloatMatrices.largestSingularValue(arg1);
            if (largest.isPresent()) {
              return largest;
            }
          }
        }
        if (matrixNorm == F.C2 && (dims[0] == 1 || dims[1] == 1)) {
          // a single row or column has one singular value, the norm of its entries: also for
          // symbolic entries, whose Gram matrix has eigenvalues 0 and that norm squared
          final IExpr entries = engine.evaluate(F.Flatten(arg1.normal(false)));
          if (entries.isList() && !entries.isNumericArgument(true)) {
            return F.Sqrt(sumOfSquaredModuli((IAST) entries));
          }
          return F.Norm(entries);
        }
        if (matrixNorm == F.C2 && dims[0] == 2 && dims[1] == 2 && !engine.isNumericMode()
            && !arg1.isNumericArgument(true)
            && ((IAST) arg1.normal(false)).exists(row -> row.isList()
                && ((IAST) row).exists(entry -> !entry.isNumber()))) {
          // a symbolic entry: numbers have their singular values computed below. Large entries
          // give a closed form too large to be of use, and the matrix stays as it is
          final IAST m = (IAST) arg1.normal(false);
          if (m.isNumericFunction(true) && m.isFree(x -> x.isInexactNumber(), false)) {
            // constants like Pi: the singular values can be compared
            final IExpr values = engine.evalQuiet(F.SingularValueList(m));
            if (values.isList() && values.argSize() > 0 && values.first().isNumericFunction(true)) {
              return values.first();
            }
          }
          final IExpr norm = TimeLimits.callOrNil(engine,
              () -> symbolicSpectralNorm2x2(m, engine), SYMBOLIC_NORM_MILLIS);
          if (norm.isPresent()) {
            return norm;
          }
          return F.NIL;
        }
        if ((matrixNorm == F.C1 || matrixNorm == F.CInfinity) && (arbitraryPrecision
            || (!engine.isNumericMode() && arg1.isFree(x -> x.isInexactNumber(), false)))) {
          return largestAbsoluteSum((IAST) arg1.normal(false), dims, matrixNorm == F.C1);
        }
        RealMatrix matrix;
        try {
          matrix = arg1.toRealMatrix();
          if (matrix != null) {
            if (dims[0] < dims[1]) {
              int d = dims[0];
              dims[0] = dims[1];
              dims[1] = d;
              matrix = matrix.transpose();
            }
            if (engine.isNumericMode() || arg1.isNumericArgument(true)) {
              if (matrixNorm.isString("Frobenius")) {
                // Frobenius or Hilbert–Schmidt norm
                return F.num(frobeniusNorm(matrix));
              } else if (matrixNorm == F.C1) {
                return F.num(matrix.getNorm1());
              } else if (matrixNorm == F.CInfinity) {
                return F.num(matrix.getNormInfty());
              }
              // spectral or operator norm
              final org.hipparchus.linear.SingularValueDecomposition svd =
                  new org.hipparchus.linear.SingularValueDecomposition(matrix);
              RealMatrix sSVD = svd.getS();
              IASTAppendable result = F.ast(S.Max, dims[1]);
              for (int i = 0; i < dims[1]; i++) {
                result.append(sSVD.getEntry(i, i));
              }
              return result;
            } else {
              if (matrixNorm.isString("Frobenius")) {
                return F.Norm(F.Flatten(arg1));
              }
            }
          } else if (matrixNorm.isString("Frobenius")) {
            // complex or symbolic entries
            return F.Norm(F.Flatten(arg1));
          } else if (matrixNorm == F.C1 || matrixNorm == F.CInfinity) {
            final IAST m = (IAST) arg1.normal(false);
            IExpr norm = largestAbsoluteSum(m, dims, matrixNorm == F.C1);
            // one inexact entry makes the norm of a numeric matrix inexact; symbolic entries keep
            // their exact numbers
            return arg1.isNumericArgument(true)
                && m.forAll(row -> ((IAST) row).forAll(x -> x.isNumericFunction(true))) ? F.N(norm)
                    : norm;
          }
          if (matrixNorm == F.C2) {
            // a symbolic matrix may have no singular values; that is no error of Norm
            IExpr singularValueList = engine.evalQuiet(F.SingularValueList(arg1));
            if (singularValueList.isList() && singularValueList.argSize() > 0) {
              return singularValueList.first();
            }
          }
          return F.NIL;

        } catch (final IndexOutOfBoundsException e) {
          return Errors.printMessage(ast.topHead(), e, engine);
        }
      }
      boolean infinite = arg1.isComplexInfinity() || (arg1.isDirectedInfinity()
          && arg1.argSize() == 1 && arg1.first().isNumericFunction(true));
      // a quantity is a scalar here; NumericQ is False for one
      boolean scalar = arg1.isNumber() || (arg1.isNumericFunction(true) && !arg1.isList())
          || infinite || arg1.isQuantity();
      if (scalar) {
        if (ast.isAST2() && !isPNormSpecification(ast.arg2())) {
          // The second argument of Norm, `1`, should be a symbol, Infinity, or a number greater
          // equal 1 for p-norms, or \"Frobenius\" for matrix norms.
          return Errors.printMessage(S.Norm, "ptype", F.List(ast.arg2()), engine);
        }
        // every norm of a scalar is its absolute value
        if (infinite) {
          return F.CInfinity;
        }
        return arg1.isNumber() ? arg1.abs() : F.Abs(arg1);
      }
      if (!arg1.isList() && !arg1.isString()) {
        // a symbolic expression may be a scalar, vector or matrix: no closed form, no error
        return F.NIL;
      }
      // The first Norm argument should be a scalar, vector or matrix.
      return Errors.printMessage(ast.topHead(), "nvm", F.CEmptyList, engine);
    }

    /**
     * Whether <code>p</code> may be the second argument of <code>Norm</code>: a symbol, a real
     * number greater equal <code>1</code>, <code>Infinity</code> or <code>"Frobenius"</code>.
     */
    private static boolean isPNormSpecification(IExpr p) {
      if (p.isString("Frobenius") || p.isInfinity()) {
        return true;
      }
      if (p.isSymbol()) {
        return true;
      }
      return p.isReal() && !p.isZero() && !p.lessThan(F.C1).isTrue();
    }

    /**
     * The largest column sum (the 1-norm) or row sum (the infinity-norm) of the absolute values of
     * the entries.
     */
    private static IExpr largestAbsoluteSum(IAST m, int[] dims, boolean columns) {
      int outer = columns ? dims[1] : dims[0];
      int inner = columns ? dims[0] : dims[1];
      IASTAppendable max = F.ast(S.Max, outer);
      for (int k = 1; k <= outer; k++) {
        IASTAppendable sum = F.PlusAlloc(inner);
        for (int l = 1; l <= inner; l++) {
          sum.append(F.Abs(columns ? m.getPart(l, k) : m.getPart(k, l)));
        }
        max.append(sum.oneIdentity0());
      }
      return max;
    }

    /**
     * The Frobenius norm, the 1-norm or the infinity-norm of a sparse matrix with the default value
     * <code>0</code> from its stored entries.
     */
    private static IExpr sparseMatrixNorm(SparseArrayExpr matrix, IExpr matrixNorm,
        EvalEngine engine) {
      if (matrixNorm.isString("Frobenius")) {
        final IASTAppendable values = F.ListAlloc(matrix.toData().size());
        matrix.toData().values().forEach(values::append);
        return values.argSize() == 0 ? F.C0 : F.Norm(values);
      }
      final int level = matrixNorm == F.C1 ? 1 : 2;
      final IExpr norm = F.Max(matrix.map(x -> engine.evaluate(F.Abs(x))).totalLevels(level, level,
          list -> engine.evaluate(list.setAtCopy(0, S.Plus))));
      return matrix.exists(IExpr::isInexactNumber) && matrix.forAll(x -> x.isNumericFunction(true))
          ? F.N(norm)
          : norm;
    }

    /** The time for the closed form of the norm of a symbolic 2x2 matrix. */
    private static final long SYMBOLIC_NORM_MILLIS = 2000L;

    /** The most leaves of the entries and of the expanded determinant term of that closed form. */
    private static final int SYMBOLIC_NORM_MAX_LEAVES = 2000;

    /** <code>e1*Conjugate(e1) + e2*Conjugate(e2) + ...</code>, the trace of the Gram matrix. */
    private static IExpr sumOfSquaredModuli(final IAST entries) {
      final IASTAppendable sum = F.PlusAlloc(entries.argSize());
      entries.forEach(e -> sum.append(F.Times(e, F.Conjugate(e))));
      return sum.oneIdentity0();
    }

    /**
     * The largest singular value of the symbolic matrix <code>{{p, q}, {s, w}}</code>: the square
     * root of the larger eigenvalue <code>(t + Sqrt(t^2 - 4*d))/2</code> of its Gram matrix, with
     * <code>t</code> the sum of the squared moduli of the entries and <code>d</code> the squared
     * modulus of the determinant.
     *
     * @return {@link F#NIL} if the entries or the expanded squared modulus of the determinant have
     *         more than {@link #SYMBOLIC_NORM_MAX_LEAVES} leaves
     */
    private static @AllowNIL IExpr symbolicSpectralNorm2x2(final IAST m, EvalEngine engine) {
      if (m.leafCount() > SYMBOLIC_NORM_MAX_LEAVES) {
        return F.NIL;
      }
      final IExpr trace = engine.evaluate(sumOfSquaredModuli((IAST) F.Flatten(m).eval(engine)));
      final IExpr p = m.getPart(1, 1);
      final IExpr q = m.getPart(1, 2);
      final IExpr s = m.getPart(2, 1);
      final IExpr w = m.getPart(2, 2);
      final IExpr det = F.Subtract(F.Times(p, w), F.Times(q, s));
      // the conjugate of each entry, as Conjugate(q*s) stays a product inside Conjugate
      final IExpr conjugateDet = F.Subtract(F.Times(F.Conjugate(p), F.Conjugate(w)),
          F.Times(F.Conjugate(q), F.Conjugate(s)));
      final IExpr detModulus = engine.evaluate(F.Expand(F.Times(det, conjugateDet)));
      if (detModulus.leafCount() > SYMBOLIC_NORM_MAX_LEAVES) {
        return F.NIL;
      }
      final IExpr root = F.Sqrt(F.Subtract(F.Sqr(trace), F.Times(F.C4, detModulus)));
      return F.Max(F.Times(F.C1DSqrt2, F.Sqrt(F.Subtract(trace, root))),
          F.Times(F.C1DSqrt2, F.Sqrt(F.Plus(trace, root))));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * Normalize(v)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculates the normalized vector <code>v</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Normalize(z)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculates the normalized complex number <code>z</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Normalize({1, 1, 1, 1})
   * {1/2,1/2,1/2,1/2}
   *
   * &gt;&gt; Normalize(1 + I)
   * (1+I)/Sqrt(2)
   *
   * &gt;&gt; Normalize(0)
   * 0
   *
   * &gt;&gt; Normalize({0})
   * {0}
   *
   * &gt;&gt; Normalize({})
   * {}
   * </pre>
   */
  private static final class Normalize extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isEmptyList()) {
        return arg1;
      }

      final IExpr normFunction = ast.isAST2() ? ast.arg2() : S.Norm;
      if (ast.isAST1() && arg1.isMatrix(false) != null) {
        // The first argument is not a number or a vector, or the second argument is not a norm
        // function that always returns a non-negative real number for any numeric argument.
        return Errors.printMessage(S.Normalize, "nlnmt2", ast, engine);
      }

      if (ast.isAST2() || arg1.isNumber() || arg1.isVector() > 0) {
        IExpr norm = engine.evaluate(F.unaryAST1(normFunction, arg1));
        if (norm.isZero()) {
          return arg1;
        }
        if (arg1.isSparseArray()) {
          ISparseArray sparseArray = (ISparseArray) arg1;
          IExpr defaultValue = sparseArray.getDefaultValue();
          if (defaultValue.isZero()) {
            ISparseArray sparseMap = sparseArray.map(x -> x.isZero() ? F.NIL : x.divide(norm));
            return sparseMap;
          }
        }

        return F.Divide(arg1, norm);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * NullSpace(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a list of vectors that span the nullspace of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href= "http://en.wikipedia.org/wiki/Kernel_%28linear_algebra%29">Wikipedia - Kernel
   * (linear algebra)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; NullSpace({{1,0,-3,0,2,-8},{0,1,5,0,-1,4},{0,0,0,1,7,-9},{0,0,0,0,0,0}})
   * {{3,-5,1,0,0,0},
   *  {-2,1,0,-7,1,0},
   *  {8,-4,0,9,0,1}}
   * </pre>
   *
   * <pre>
   * ```
   * &gt;&gt; NullSpace({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}})
   * {{1,-2,1}}
   *
   * &gt;&gt; A = {{1, 1, 0}, {1, 0, 1}, {0, 1, 1}}
   * &gt;&gt; NullSpace(A)
   * {}
   *
   * &gt;&gt; MatrixRank(A)
   * 3
   * </pre>
   *
   * <p>
   * Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.<br>
   *
   * <pre>
   * &gt;&gt; NullSpace({1, {2}})
   * NullSpace({1, {2}})
   * </pre>
   */
  private static class NullSpace extends AbstractFunctionOptionEvaluator {

    /** A fraction, or a complex number with a fraction as real or imaginary part. */
    private static boolean isFractionalNumber(IExpr x) {
      if (x.isFraction()) {
        return true;
      }
      return x.isComplex()
          && (((IComplex) x).re().isFraction() || ((IComplex) x).im().isFraction());
    }

    /**
     * Multiply the row vectors by the denominators {@link S#LCM} if all values are of type
     * {@link IRational} or of type {@link IComplex} (a complex number with rational real and
     * imaginary part).
     *
     * @param nullspaceVectors
     * @param engine
     */
    private static void pullOutDenominators(IASTMutable nullspaceVectors, EvalEngine engine) {
      for (int i = 1; i < nullspaceVectors.size(); i++) {
        IAST vector = (IAST) nullspaceVectors.get(i);
        if (vector.argSize() > 0 && vector.forAll(x -> x.isRational() || x.isComplex())) {
          IRational lcm = F.C1;
          for (int j = 1; j < vector.size(); j++) {
            IExpr arg = vector.get(j);
            if (arg.isRational()) {
              IRational rational = (IRational) arg;
              if (!rational.isZero() && !rational.isOne()) {
                lcm = (IRational) lcm.lcm(rational.denominator());
              }
            } else {
              // the real and the imaginary part can have different denominators
              IComplex complex = (IComplex) arg;
              lcm = (IRational) lcm.lcm(complex.re().denominator());
              lcm = (IRational) lcm.lcm(complex.im().denominator());
            }
          }
          if (!lcm.isOne() && !lcm.isZero()) {
            IASTAppendable normalizedVector = F.ListAlloc(vector.argSize());
            for (int j = 1; j < vector.size(); j++) {
              IExpr arg = vector.get(j);
              if (!arg.isZero()) {
                arg = engine.evaluate(F.Times(lcm, arg));
              }
              normalizedVector.append(arg);
            }
            nullspaceVectors.set(i, normalizedVector);
          }
        }
      }
    }

    /** The basis vectors which the row reduction of <code>arg1</code> has found, or none. */
    private static IExpr toVectors(IExpr arg1, FieldMatrix<IExpr> nullspace, EvalEngine engine) {
      if (nullspace == null) {
        return F.CEmptyList;
      }
      IASTMutable nullspaceVectors = Convert.matrix2List(nullspace);
      if (arg1.isFree(NullSpace::isFractionalNumber, false)) {
        // a matrix with fractions keeps the free variable 1: {{1/2,1/3}} gives {{-2/3,1}}
        pullOutDenominators(nullspaceVectors, engine);
      }

      // the vectors come from the raw field operations of the row reduction, which leave
      // unrationalized denominators, so normalize the entries. The rows are already ordered by
      // descending free variable; sorting them by value here would destroy that order
      return Convert.simplifyMatrixEntries(nullspaceVectors, engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, IAST originalAST) {
      FieldMatrix<IExpr> matrix;
      // options: Method (not used), Modulus, Tolerance, ZeroTest
      IInteger modulus = modulusOption(options[1]);
      if (modulus != null) {
        return nullSpaceModulus(ast.arg1(), modulus, engine);
      }
      IExpr tolerance = options[2];
      IExpr zeroTest = options[3];
      final Predicate<IExpr> zeroChecker;
      if (zeroTest == S.Automatic && tolerance == S.Automatic) {
        // the tolerance fits only to the scaled columns of a matrix of machine numbers
        final Predicate<IExpr> machineTest = ast.arg1().isMatrix() != null
            ? AbstractMatrix1Expr.machinePivotTest((IAST) ast.arg1().normal(false))
            : null;
        zeroChecker = machineTest != null ? machineTest : AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST;
      } else {
        zeroChecker = AbstractMatrix1Expr.optionZeroTest(ast, engine, zeroTest, tolerance);
      }
      boolean togetherMode = engine.isTogetherMode();
      try {
        engine.setTogetherMode(true);
        int[] dims = ast.arg1().isMatrix();
        if (dims != null) {
          matrix = Convert.list2Matrix(ast.arg1());
          if (matrix != null) {
            FieldMatrix<IExpr> nullspace = null;
            RuntimeException failure = null;
            try {
              nullspace = nullSpace(matrix, zeroChecker);
            } catch (final MathRuntimeException | IndexOutOfBoundsException e) {
              // the pivots of an ill-conditioned matrix don't fit together
              failure = e;
            }
            if (zeroTest == S.Automatic) {
              final int found =
                  failure != null ? -1 : nullspace == null ? 0 : nullspace.getRowDimension();
              final IAST singularVectors = nullSingularVectors((IAST) ast.arg1().normal(false),
                  tolerance, found, engine);
              if (singularVectors.isPresent()) {
                return singularVectors;
              }
            }
            if (failure != null) {
              throw failure;
            }
            return toVectors(ast.arg1(), nullspace, engine);
          }
        }
      } catch (final MathRuntimeException | ClassCastException | IndexOutOfBoundsException e) {
        // org.hipparchus.exception.MathIllegalArgumentException
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }

      return F.NIL;
    }

    /**
     * The right singular vectors of a matrix of inexact numbers for the singular values which don't
     * count in {@link S#MatrixRank}. The pivots of an ill-conditioned matrix like
     * <code>N(HilbertMatrix(12))</code> aren't small enough to show them.
     *
     * @param found the number of vectors which the row reduction has found, <code>-1</code> if it
     *        has failed
     * @return {@link F#NIL} if the vectors of the row reduction are to be used
     */
    private static @AllowNIL IAST nullSingularVectors(IAST matrix, IExpr tolerance, int found,
        EvalEngine engine) {
      final int rank = MatrixRank.numericRank(matrix, tolerance, engine);
      if (rank < 0) {
        return F.NIL;
      }
      final int columns = matrix.arg1().argSize();
      final int count = columns - rank;
      final boolean precise = ApfloatMatrices.precision(matrix) >= 0;
      // a pivot which has lost all of its digits counts as zero in the row reduction
      final boolean tooMany = found > count && precise && tolerance == S.Automatic;
      if (count <= found && !tooMany) {
        return F.NIL;
      }
      if (count == 0) {
        return F.CEmptyList;
      }
      if (precise) {
        return preciseSingularVectors(matrix, rank, engine);
      }
      final double[][] numbers = MatrixRank.machineNumbers(matrix, engine);
      if (numbers == null) {
        return F.NIL;
      }
      // a zero row for every missing one, so that there are as many vectors as columns
      final int size = numbers[0].length;
      final double[][] square = new double[Math.max(numbers.length, size)][size];
      System.arraycopy(numbers, 0, square, 0, numbers.length);
      final RealMatrix v = new org.hipparchus.linear.SingularValueDecomposition(
          MatrixUtils.createRealMatrix(square)).getV();
      if (size != columns) {
        return complexSingularVectors(v, rank, columns);
      }
      return F.mapRange(rank, columns, i -> {
        final double[] vector = v.getColumn(i);
        int last = columns - 1;
        while (last > 0 && Math.abs(vector[last]) < MACHINE_RANK_TOLERANCE) {
          last--;
        }
        final double sign = vector[last] < 0.0 ? -1.0 : 1.0;
        return F.mapRange(0, columns, j -> F.num(vector[j] == 0.0 ? 0.0 : sign * vector[j]));
      });
    }

    /** The last right singular vectors of a matrix with more than machine precision. */
    private static @AllowNIL IAST preciseSingularVectors(IAST matrix, int rank, EvalEngine engine) {
      final IAST usv = ApfloatMatrices.singularValueDecomposition(matrix);
      if (usv.isNIL()) {
        return F.NIL;
      }
      final IAST v = (IAST) engine.evaluate(F.Transpose(usv.arg3()));
      if (v.argSize() != matrix.arg1().argSize()) {
        return F.NIL;
      }
      return F.mapRange(rank + 1, v.size(), i -> {
        final IAST vector = (IAST) v.get(i);
        final double cut = MACHINE_RANK_TOLERANCE;
        int last = vector.argSize();
        while (last > 1 && Math.abs(vector.get(last).evalf()) < cut) {
          last--;
        }
        return vector.get(last).isNegative() ? engine.evaluate(F.Negate(vector)) : vector;
      });
    }

    /**
     * Orthonormal complex vectors from the singular vectors <code>(u,w)</code> of the real matrix
     * <code>{{B,-C},{C,B}}</code>. Each vector <code>u+I*w</code> appears there twice, also as a
     * multiple by <code>I</code>.
     */
    private static IAST complexSingularVectors(RealMatrix v, int rank, int columns) {
      final int count = columns - rank;
      final List<Complex[]> candidates = new ArrayList<Complex[]>();
      for (int i = 2 * rank; i < 2 * columns; i++) {
        final Complex[] vector = new Complex[columns];
        for (int j = 0; j < columns; j++) {
          vector[j] = new Complex(v.getEntry(j, i), v.getEntry(j + columns, i));
        }
        candidates.add(vector);
      }
      return F.mapRange(0, count, n -> {
        Complex[] longest = candidates.get(0);
        for (Complex[] candidate : candidates) {
          if (squaredNorm(candidate) > squaredNorm(longest)) {
            longest = candidate;
          }
        }
        int last = columns - 1;
        while (last > 0 && longest[last].norm() < MACHINE_RANK_TOLERANCE) {
          last--;
        }
        // the last entry is positive
        final Complex factor = longest[last].conjugate()
            .divide(longest[last].norm() * Math.sqrt(squaredNorm(longest)));
        final Complex[] unit = new Complex[columns];
        for (int j = 0; j < columns; j++) {
          unit[j] = longest[j].multiply(factor);
        }
        for (Complex[] candidate : candidates) {
          Complex product = Complex.ZERO;
          for (int j = 0; j < columns; j++) {
            product = product.add(unit[j].conjugate().multiply(candidate[j]));
          }
          for (int j = 0; j < columns; j++) {
            candidate[j] = candidate[j].subtract(product.multiply(unit[j]));
          }
        }
        final int positive = last;
        return F.mapRange(0, columns, j -> j == positive || unit[j].getImaginary() == 0.0
            ? F.num(unit[j].getReal() == 0.0 ? 0.0 : unit[j].getReal())
            : F.complexNum(unit[j]));
      });
    }

    private static double squaredNorm(Complex[] vector) {
      double sum = 0.0;
      for (Complex x : vector) {
        sum += x.getReal() * x.getReal() + x.getImaginary() * x.getImaginary();
      }
      return sum;
    }

    /**
     * A basis of the null space of the matrix over the integers modulo <code>modulus</code>. The
     * free columns of the reduced row echelon form give one basis vector each.
     */
    private static @AllowNIL IExpr nullSpaceModulus(IExpr arg1, IInteger modulus, EvalEngine engine) {
      int[] dim = arg1.isMatrix();
      if (dim == null) {
        return F.NIL;
      }
      IInteger[][] m = modularMatrix((IAST) arg1.normal(false), modulus);
      if (m == null) {
        return F.NIL;
      }
      int[] pivotColumns = modularRowReduce(m, modulus);
      if (pivotColumns == null) {
        return modularFailed(S.NullSpace, arg1, modulus, engine);
      }
      final int cols = dim[1];
      boolean[] isPivot = new boolean[cols];
      int[] pivotOfColumn = new int[cols];
      for (int i = 0; i < pivotColumns.length; i++) {
        isPivot[pivotColumns[i]] = true;
        pivotOfColumn[pivotColumns[i]] = i;
      }
      IASTAppendable result = F.ListAlloc(cols - pivotColumns.length);
      // the free variables are enumerated from the last column to the first one, which is the
      // order NullSpace uses for the exact case too
      for (int free = cols - 1; free >= 0; free--) {
        if (isPivot[free]) {
          continue;
        }
        IASTAppendable vector = F.ListAlloc(cols);
        for (int j = 0; j < cols; j++) {
          if (j == free) {
            vector.append(F.C1);
          } else if (isPivot[j]) {
            vector.append(m[pivotOfColumn[j]][free].negate().mod(modulus));
          } else {
            vector.append(F.C0);
          }
        }
        result.append(vector);
      }
      if (result.argSize() == 0) {
        return F.CEmptyList;
      }
      result.isMatrix(true);
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, ROW_REDUCE_OPTIONS, ROW_REDUCE_DEFAULTS);
    }
  }


  private static class Orthogonalize extends AbstractEvaluator {

    static final IBuiltInSymbol oneStep = F.localBiFunction("oneStep", (vec, vecmat) -> {
      if (vecmat.isEmptyList()) {
        return vec;
      }
      EvalEngine engine = EvalEngine.get();
      IAST list = (IAST) vecmat;
      IASTAppendable plus = F.PlusAlloc(list.size());
      plus.append(vec);

      for (int i = 1; i <= list.argSize(); i++) {
        IExpr u_i = list.get(i);
        IExpr denom = engine.evaluate(F.Dot(u_i, F.Conjugate(u_i)));

        // Skip projection if the basis vector is a zero vector
        if (!engine.evaluate(F.PossibleZeroQ(denom)).isTrue()) {
          IExpr proj = F.Times(F.CN1, F.Dot(vec, F.Conjugate(u_i)), F.Power(denom, F.CN1), u_i);
          plus.append(proj);
        }
      }
      return engine.evaluate(plus);
    });

    /** The values of the option <code>Method</code>. */
    private static final java.util.Set<String> METHODS = java.util.Set.of("GramSchmidt",
        "ModifiedGramSchmidt", "Reorthogonalization", "Householder");

    /**
     * The name of the method which is given by the option <code>Method</code>.
     *
     * @return <code>""</code> for the default method and <code>null</code> (after a message) for an
     *         unknown method
     */
    private static String method(IAST ast, EvalEngine engine) {
      if (!ast.isAST2() || !ast.arg2().isRuleAST() || ast.arg2().first() != S.Method
          || ast.arg2().second() == S.Automatic) {
        return "";
      }
      IExpr method = ast.arg2().second();
      if (!method.isString() || !METHODS.contains(method.toString())) {
        // `1` is not a valid value for the Method option.
        Errors.printMessage(S.Orthogonalize, "orbop", F.list(method), engine);
        return null;
      }
      return method.toString();
    }

    /**
     * The rows of the matrix <code>q</code> of the Householder QR decomposition of the matrix with
     * the given vectors as columns. A reflection maps a column to the negative of the sign of its
     * first element, the last element of a square matrix isn't reflected.
     */
    private static IAST householder(RealMatrix vectors) {
      final int size = vectors.getColumnDimension();
      final int count = vectors.getRowDimension();
      double[][] columns = vectors.getData();
      double[][] reflectors = new double[Math.min(count, size)][];
      for (int k = 0; k < reflectors.length; k++) {
        double[] v = java.util.Arrays.copyOfRange(columns[k], k, size);
        double norm = new org.hipparchus.linear.ArrayRealVector(v, false).getNorm();
        if (norm == 0.0 || v.length == 1) {
          continue;
        }
        v[0] += v[0] >= 0.0 ? norm : -norm;
        reflectors[k] = v;
        for (int j = k; j < count; j++) {
          reflect(v, columns[j], k);
        }
      }
      return F.mapRange(0, count, j -> {
        double[] row = new double[size];
        if (j < size) {
          row[j] = 1.0;
        }
        for (int k = reflectors.length - 1; k >= 0; k--) {
          if (reflectors[k] != null) {
            reflect(reflectors[k], row, k);
          }
        }
        return new ASTRealVector(row, false);
      });
    }

    /**
     * Modified Gram-Schmidt orthonormalization of the rows with the Hermitian inner product
     * <code>u.Conjugate(v)</code>, the inner product of the exact path. A row which depends on the
     * rows before it gives a zero vector.
     */
    private static Complex[][] complexOrthonormalize(Complex[][] rows) {
      final List<Complex[]> basis = new ArrayList<Complex[]>(rows.length);
      final Complex[][] result = new Complex[rows.length][];
      for (int k = 0; k < rows.length; k++) {
        Complex[] w = rows[k].clone();
        final double originalNorm = complexNorm(w);
        for (Complex[] q : basis) {
          // the coefficient w.Conjugate(q), q is normalized
          Complex coefficient = Complex.ZERO;
          for (int i = 0; i < w.length; i++) {
            coefficient = coefficient.add(w[i].multiply(q[i].conjugate()));
          }
          for (int i = 0; i < w.length; i++) {
            w[i] = w[i].subtract(coefficient.multiply(q[i]));
          }
        }
        final double norm = complexNorm(w);
        if (norm <= Config.DOUBLE_TOLERANCE * Math.max(1.0, originalNorm)) {
          java.util.Arrays.fill(w, Complex.ZERO);
          result[k] = w;
          continue;
        }
        for (int i = 0; i < w.length; i++) {
          w[i] = w[i].divide(norm);
        }
        basis.add(w);
        result[k] = w;
      }
      return result;
    }

    /** The Euclidean norm <code>Sqrt(Sum(Abs(z_i)^2))</code>. */
    private static double complexNorm(Complex[] vector) {
      double sum = 0.0;
      for (Complex z : vector) {
        sum += z.getReal() * z.getReal() + z.getImaginary() * z.getImaginary();
      }
      return Math.sqrt(sum);
    }

    /**
     * Reflect the elements starting at <code>offset</code> at the plane normal to <code>v</code>.
     */
    private static void reflect(double[] v, double[] vector, int offset) {
      double product = 0.0;
      double square = 0.0;
      for (int i = 0; i < v.length; i++) {
        product += v[i] * vector[i + offset];
        square += v[i] * v[i];
      }
      final double factor = 2.0 * product / square;
      for (int i = 0; i < v.length; i++) {
        vector[i + offset] -= factor * v[i];
      }
    }

    /**
     * Gram-Schmidt orthonormalization of the elements of <code>list</code> with the inner product
     * <code>f(u, v)</code>: <code>w_k = e_k - Sum(f(e_k, w_j) / f(w_j, w_j) * w_j)</code> is
     * normalized to <code>w_k / Sqrt(f(w_k, w_k))</code>; a dependent element gives <code>0</code>.
     */
    private static IExpr gramSchmidt(IAST list, IExpr f, EvalEngine engine) {
      java.util.List<IExpr> orthogonal = new ArrayList<IExpr>();
      java.util.List<IExpr> squares = new ArrayList<IExpr>();
      IASTAppendable result = F.ListAlloc(list.argSize());
      for (int k = 1; k < list.size(); k++) {
        engine.checkTimeLimit();
        IExpr e = list.get(k);
        IASTAppendable w = F.PlusAlloc(orthogonal.size() + 1);
        w.append(e);
        for (int j = 0; j < orthogonal.size(); j++) {
          IExpr wj = orthogonal.get(j);
          w.append(F.Times(F.CN1, F.binaryAST2(f, e, wj), F.Power(squares.get(j), F.CN1), wj));
        }
        IExpr wk = engine.evaluate(w);
        IExpr square = engine.evaluate(F.binaryAST2(f, wk, wk));
        if (engine.evaluate(F.PossibleZeroQ(square)).isTrue()) {
          result.append(engine.evaluate(F.Times(F.C0, wk)));
          continue;
        }
        orthogonal.add(wk);
        squares.add(square);
        result.append(engine.evaluate(F.Times(F.Power(square, F.CN1D2), wk)));
      }
      return result;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isSparseArray()) {
        arg1 = arg1.normal(false);
      }
      if (ast.isAST2() && !ast.arg2().isRuleAST() && arg1.isList()) {
        // an inner product function
        return gramSchmidt((IAST) arg1, ast.arg2(), engine);
      }
      int[] dim = arg1.isMatrix();
      if (dim != null) {
        final String method = method(ast, engine);
        if (method == null) {
          return F.NIL;
        }
        boolean isNumeric = arg1.isNumericMode();
        // numbers of a higher precision keep it in the Gram-Schmidt steps below
        final boolean arbitraryPrecision = arg1.has(IExpr::isArbitraryPrecisionNumber, false);
        if (isNumeric && !arbitraryPrecision) {
          RealMatrix realMatrix = arg1.toRealMatrix();
          if (realMatrix != null) {
            if (method.equals("Householder")) {
              return householder(realMatrix);
            }
            final int length = realMatrix.getRowDimension();
            ArrayList<RealVector> arrayList = new ArrayList<RealVector>(length);
            for (int i = 0; i < length; i++) {
              arrayList.add(realMatrix.getRowVector(i));
            }
            try {
              final List<RealVector> basis = MatrixUtils.orthonormalize(arrayList,
                  Config.DOUBLE_TOLERANCE, DependentVectorsHandler.ADD_ZERO_VECTOR);
              if (basis != null) {
                return F.mapRange(0, length, i -> Convert.realVectors2List(basis.get(i)));
              }
            } catch (MathIllegalArgumentException mex) {
              return Errors.printMessage(ast.topHead(), mex, engine);
            }
            return F.NIL;
          } else {
            FieldMatrix<Complex> list2ComplexMatrix = Convert.list2ComplexMatrix(arg1);
            if (list2ComplexMatrix != null) {
              final Complex[][] basis = complexOrthonormalize(list2ComplexMatrix.getData());
              return F.mapRange(0, basis.length, i -> Convert
                  .complexVector2List(new org.hipparchus.linear.ArrayFieldVector<Complex>(basis[i],
                      false)));
            }
            return F.NIL;
          }
        }

        if (!method.isEmpty() && !method.equals("GramSchmidt") && !arbitraryPrecision) {
          // The option Method -> `1` cannot be used with exact precision vectors. It is replaced
          // with Method -> GramSchmidt.
          Errors.printMessage(S.Orthogonalize, "ornex", F.list(F.$str(method)), engine);
        }
        // Gram-Schmidt orthogonalization
        return F.Map(F.Function(F.Normalize(F.Slot1)), //
            F.Fold(F.Function(F.Append(F.Slot1, F.binaryAST2(oneStep, F.Slot2, F.Slot1))),
                F.CEmptyList, arg1))
            .eval(engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  private static class PauliMatrix extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      int m = ast.arg1().toMachineInt();
      if (m < 0) {
        return F.NIL;
      }
      switch (m) {
        case 0:
          // identity matrix
          return F.list(F.list(F.C1, F.C0), F.list(F.C0, F.C1));
        case 1:
          return F.list(F.list(F.C0, F.C1), F.list(F.C1, F.C0));
        case 2:
          return F.list(F.list(F.C0, F.CNI), F.list(F.CI, F.C0));
        case 3:
          return F.list(F.list(F.C1, F.C0), F.list(F.C0, F.CN1));
        case 4:
          // identity matrix
          return F.list(F.list(F.C1, F.C0), F.list(F.C0, F.C1));
        default:
          break;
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


  /**
   *
   *
   * <pre>
   * Projection(vector1, vector2)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Find the orthogonal projection of <code>vector1</code> onto another <code>vector2</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Projection(vector1, vector2, ipf)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * Find the orthogonal projection of <code>vector1</code> onto another <code>vector2</code> using
   * the inner product function <code>ipf</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Projection({5, I, 7}, {1, 1, 1})
   * {4+I*1/3,4+I*1/3,4+I*1/3}
   * </pre>
   */
  private static class Projection extends AbstractEvaluator {

    /**
     * Create a binary function &quot"dot product&quot; <code>head(u,v)</code> and evaluate it.
     *
     * @param head the header of the binary function
     * @param u the first argument of the function
     * @param v the second argument of the function
     * @param engine the evaluation engine
     * @return the evaluated <code>head(u,v)</code> AST.
     */
    private static IExpr dotProduct(IExpr head, IExpr u, IExpr v, EvalEngine engine) {
      return F.binaryAST2(head, u, v)//
          .eval(engine);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      int dim1 = arg1.isVector();
      int dim2 = arg2.isVector();
      if (dim1 > 0 && dim1 == dim2 && ((IAST) arg2.normal(false)).forAll(IExpr::isZero)) {
        // the projection onto the zero vector is the zero vector
        return arg2.normal(false);
      }

      if (ast.size() == 4) {
        IExpr head = ast.arg3();
        if (dim1 >= 0) {
          if (dim1 != dim2) {
            // The vectors `1` and `2` have different lengths.
            return Errors.printMessage(ast.topHead(), "length", F.List(arg1, arg2), engine);
          }
          if (dim1 == 0) {
            return F.CEmptyList;
          }
          if (head == S.Dot) {
            FieldVector<IExpr> u = Convert.list2Vector(arg1);
            FieldVector<IExpr> v = Convert.list2Vector(arg2);
            if (u != null && v != null) {
              return Convert.vector2List(u.projection(v));
            }
          }
        }
        IExpr u = arg1;
        IExpr v = arg2;
        // evaluated as a product: 0 times a list is a list of zeros
        return engine.evaluate(
            F.Times(dotProduct(head, u, v, engine).divide(dotProduct(head, v, v, engine)), v));
      }
      if (dim1 > 0 && dim2 < 0) {
        int[] dims = arg2.isMatrix(false);
        if (dims != null && dims[1] == dim1) {
          return projectionOnSpan((IAST) arg1, (IAST) arg2, engine);
        }
      }
      if (dim1 >= 0) {
        if (dim1 != dim2) {
          // The vectors `1` and `2` have different lengths.
          return Errors.printMessage(ast.topHead(), "length", F.List(arg1, arg2), engine);
        }
        if (dim1 == 0) {
          return F.CEmptyList;
        }
        FieldVector<IExpr> u = Convert.list2Vector(arg1);
        FieldVector<IExpr> v = Convert.list2Vector(arg2);
        FieldVector<IExpr> vConjugate = v.copy();
        for (int i = 0; i < dim2; i++) {
          vConjugate.setEntry(i, vConjugate.getEntry(i).conjugate());
        }

        return Convert
            .vector2List(v.mapMultiply(u.dotProduct(vConjugate).divide(v.dotProduct(vConjugate))));
      }

      return F.NIL;
    }

    /**
     * The orthogonal projection of the vector <code>u</code> onto the space spanned by the rows of
     * <code>matrix</code>: the rows are orthogonalized with the inner product
     * <code>a . Conjugate(b)</code>, rows which depend on the earlier ones are dropped, and the
     * projections onto the orthogonal rows are added.
     */
    private static IExpr projectionOnSpan(IAST u, IAST matrix, EvalEngine engine) {
      java.util.List<IExpr> basis = new java.util.ArrayList<IExpr>();
      java.util.List<IExpr> norms = new java.util.ArrayList<IExpr>();
      IExpr result = F.constantArray(F.C0, u.argSize());
      for (int i = 1; i < matrix.size(); i++) {
        engine.checkTimeLimit();
        IExpr w = matrix.get(i);
        for (int k = 0; k < basis.size(); k++) {
          IExpr b = basis.get(k);
          w = engine.evaluate(
              F.Subtract(w, F.Times(F.Divide(F.Dot(w, F.Conjugate(b)), norms.get(k)), b)));
        }
        IExpr norm = engine.evaluate(F.Together(F.Dot(w, F.Conjugate(w))));
        if (norm.isZero()) {
          continue;
        }
        basis.add(w);
        norms.add(norm);
        result = F.Plus(result, F.Times(F.Divide(F.Dot(u, F.Conjugate(w)), norm), w));
      }
      return engine.evaluate(F.Together(result));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   *
   *
   * <pre>
   * PseudoInverse(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the Moore-Penrose pseudoinverse of the <code>matrix</code>. If <code>matrix</code> is
   * invertible, the pseudoinverse equals the inverse.
   *
   * </blockquote>
   *
   * <p>
   * An exact or symbolic <code>matrix</code> is computed exactly; a matrix with inexact entries is
   * computed with the numerically stable singular value decomposition.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Moore%E2%80%93Penrose_pseudoinverse">Wikipedia:
   * Moore-Penrose pseudoinverse</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PseudoInverse({{1, 2}, {3, 4}})
   * {{-2,1},
   *  {3/2,-1/2}}
   * &gt;&gt; PseudoInverse({{1, 2}, {2, 3}, {3, 4}})
   * {{-11/6,-1/3,7/6},
   *  {4/3,1/3,-2/3}}
   * &gt;&gt; PseudoInverse({{1, 2, 0}, {2, 3, 0}, {3, 4, 1}})
   * {{-3,2,0},
   *  {2,-1,0},
   *  {1,-2,1}}
   * &gt;&gt; PseudoInverse({{1.0, 2.5}, {2.5, 1.0}})
   * {{-0.19047619047619038,0.47619047619047616},
   *  {0.47619047619047616,-0.1904761904761904}}
   * </pre>
   *
   * <p>
   * Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.
   *
   * <pre>
   * &gt;&gt; PseudoInverse({1, {2}})
   * PseudoInverse({1, {2}})
   * </pre>
   */
  /**
   * A singular value of a machine matrix which is smaller than this multiple of the largest one is
   * zero: it is below what the rounding of the entries resolves (100 times the machine epsilon).
   */
  private static final double MACHINE_RANK_TOLERANCE = 100.0 * Math.ulp(1.0);

  /**
   * The singular values of a machine matrix, in decreasing order, without the ones which count as
   * zero by {@link #MACHINE_RANK_TOLERANCE}.
   */
  private static double[] machineSingularValues(
      org.hipparchus.linear.SingularValueDecomposition svd) {
    return singularValuesAbove(svd, MACHINE_RANK_TOLERANCE);
  }

  /**
   * The singular values, in decreasing order, which are larger than <code>tolerance</code> times
   * the largest one.
   */
  private static double[] singularValuesAbove(
      org.hipparchus.linear.SingularValueDecomposition svd, double tolerance) {
    double[] values = svd.getSingularValues();
    int rank = 0;
    final double cutoff = values.length > 0 ? tolerance * values[0] : 0.0;
    while (rank < values.length && values[rank] > 0.0 && values[rank] >= cutoff) {
      rank++;
    }
    return Arrays.copyOf(values, rank);
  }

  /**
   * The Moore-Penrose inverse <code>V.Inverse(S).Transpose(U)</code> of a machine matrix, where the
   * singular values which count as zero by {@link #MACHINE_RANK_TOLERANCE} are left out, so that a
   * numerically singular matrix doesn't get huge entries.
   *
   * @param matrix a real <code>m x n</code> matrix
   * @return the <code>n x m</code> pseudo-inverse
   */
  public static RealMatrix machinePseudoInverse(RealMatrix matrix) {
    return machinePseudoInverse(matrix, MACHINE_RANK_TOLERANCE);
  }

  /**
   * The Moore-Penrose inverse without the singular values which are not larger than
   * <code>tolerance</code> times the largest one.
   */
  private static RealMatrix machinePseudoInverse(RealMatrix matrix, double tolerance) {
    final org.hipparchus.linear.SingularValueDecomposition svd =
        new org.hipparchus.linear.SingularValueDecomposition(matrix);
    final double[] values = singularValuesAbove(svd, tolerance);
    final RealMatrix u = svd.getU();
    final RealMatrix v = svd.getV();
    final int rows = matrix.getColumnDimension();
    final int columns = matrix.getRowDimension();
    final double[][] result = new double[rows][columns];
    for (int k = 0; k < values.length; k++) {
      for (int i = 0; i < rows; i++) {
        final double factor = v.getEntry(i, k) / values[k];
        for (int j = 0; j < columns; j++) {
          result[i][j] += factor * u.getEntry(j, k);
        }
      }
    }
    return MatrixUtils.createRealMatrix(result);
  }

  private static final class PseudoInverse extends AbstractMatrix1Matrix {
    protected static final PseudoInverse CONST = new PseudoInverse();

    @Override
    public int[] checkMatrixDimensions(IExpr arg1) {
      return Convert.checkNonEmptyRectangularMatrix(S.PseudoInverse, arg1);
    }

    /**
     * A matrix with inexact entries is computed with the numerically stable SVD; an exact or
     * symbolic matrix is computed exactly by {@link #matrixEval(FieldMatrix, Predicate)}.
     */
    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine, final IAST originalAST) {
      IExpr arg1 = ast.arg1();
      if (arg1.isMatrix() != null) {
        FieldMatrix<IExpr> matrix = Convert.list2Matrix(arg1);
        if (matrix != null && isInexactMatrix(matrix)) {
          return numericEval(originalAST, engine);
        }
      }
      return super.evaluate(ast, argSize, options, engine, originalAST);
    }

    /**
     * The value of the option <code>Tolerance</code> is relative to the largest singular value:
     * the smaller ones count as zero.
     */
    @Override
    public @AllowNIL IExpr numericEval(final IAST ast, final EvalEngine engine) {
      if (ast.argSize() > 1 && !engine.isArbitraryMode()) {
        final IExpr[] options = new IExpr[2];
        determineOptions(options, ast, ast.argSize(), expectedArgSize(ast),
            new IBuiltInSymbol[] {S.ZeroTest, S.Tolerance}, engine);
        final double tolerance = options[1] == S.Automatic || options[1] == null ? Double.NaN
            : options[1].toDoubleDefault(Double.NaN);
        if (tolerance > 0.0 && checkMatrixDimensions(ast.arg1()) != null) {
          final RealMatrix matrix = ast.arg1().toRealMatrix();
          if (matrix != null) {
            return Convert.realMatrix2List(machinePseudoInverse(matrix, tolerance));
          }
          final FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(ast.arg1());
          if (complexMatrix != null) {
            return Convert.complexMatrix2List(complexPseudoInverse(complexMatrix, tolerance));
          }
        }
      }
      return super.numericEval(ast, engine);
    }

    @Override
    public FieldMatrix<IExpr> matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
      return pseudoInverseMatrix(matrix, zeroChecker);
    }

    @Override
    public RealMatrix realMatrixEval(RealMatrix matrix) {
      return machinePseudoInverse(matrix);
    }

    @Override
    public FieldMatrix<Complex> complexMatrixEval(FieldMatrix<Complex> matrix) {
      return complexPseudoInverse(matrix, MACHINE_RANK_TOLERANCE);
    }

    private static FieldMatrix<Complex> complexPseudoInverse(FieldMatrix<Complex> matrix,
        double tolerance) {
      // the pseudoinverse of the real matrix {{B,-C},{C,B}} of a matrix B+I*C has the same form
      final int rows = matrix.getRowDimension();
      final int columns = matrix.getColumnDimension();
      final double[][] embedding = new double[2 * rows][2 * columns];
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < columns; j++) {
          final Complex x = matrix.getEntry(i, j);
          embedding[i][j] = x.getReal();
          embedding[i][j + columns] = -x.getImaginary();
          embedding[i + rows][j] = x.getImaginary();
          embedding[i + rows][j + columns] = x.getReal();
        }
      }
      final RealMatrix inverse = machinePseudoInverse(MatrixUtils.createRealMatrix(embedding), tolerance);
      final FieldMatrix<Complex> result = MatrixUtils.createFieldMatrix(matrix.getField(), columns, rows);
      for (int i = 0; i < columns; i++) {
        for (int j = 0; j < rows; j++) {
          result.setEntry(i, j,
              new Complex(inverse.getEntry(i, j), inverse.getEntry(i + columns, j)));
        }
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, new IBuiltInSymbol[] {S.ZeroTest, S.Tolerance},
          new IExpr[] {S.Automatic, S.Automatic});
    }
  }



  /**
   *
   *
   * <pre>
   * QRDecomposition(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * computes the QR decomposition of the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; QRDecomposition({{1, 2}, {3, 4}, {5, 6}})
   * {
   * {{-0.16903085094570325,0.8970852271450604,0.4082482904638636},
   *  {-0.50709255283711,0.2760262237369421,-0.8164965809277258},
   *  {-0.8451542547285165,-0.3450327796711773,0.40824829046386274}},
   * {{-5.916079783099616,-7.437357441610944},
   *  {0.0,0.828078671210824},
   *  {0.0,0.0}}}
   * </pre>
   */
  private static class QRDecomposition extends AbstractFunctionEvaluator {

    // @Override
    // public int[] checkMatrixDimensions(IExpr arg1) {
    // return Convert.checkNonEmptyRectangularMatrix(S.QRDecomposition, arg1);
    // }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.exists(IExpr::isSparseArray)) {
        // both matrices of the decomposition are lists
        return SparseArrayExpr.evalNormal(ast, false, engine);
      }
      if (ast.isAST2()) {
        return ast.arg2() == S.Full ? fullDecomposition(ast.arg1(), engine) : F.NIL;
      }
      boolean togetherMode = engine.isTogetherMode();

      try {
        final IExpr arg1 = ast.arg1();
        int[] dim = arg1.isMatrix();
        if (dim != null) {
          if (dim[0] > 0 && dim[1] > 0 && engine.isSymbolicMode(S.QRDecomposition.getAttributes())
              && ((IAST) arg1).forAll(row -> ((IAST) row)
                  .forAll(x -> x.isNumericFunction(true) && !x.isInexactNumber()))) {
            IExpr gramSchmidt = exactQR((IAST) arg1, dim, engine);
            if (gramSchmidt.isPresent()) {
              return gramSchmidt;
            }
          }
          if (!engine.isArbitraryMode()
              && ((IAST) arg1).exists(row -> ((IAST) row).exists(x -> x.isInexactNumber()))) {
            final FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(arg1);
            if (complexMatrix != null) {
              return householderQR(complexMatrix);
            }
          }
          if (engine.isSymbolicMode(S.QRDecomposition.getAttributes())) {
            // TODO improve for symbolic calculations
            // TODO https://github.com/Hipparchus-Math/hipparchus/issues/137
            final FieldMatrix<IExpr> matrix = Convert.list2Matrix(arg1);
            if (matrix != null) {
              engine.setTogetherMode(true);
              FieldQRDecomposition<IExpr> ed = new FieldQRDecomposition<IExpr>(matrix);
              FieldMatrix<IExpr> q = ed.getQ();
              // IASTAppendable qMatrix = Convert.matrix2List(q);
              // if (qMatrix != null) {
              q = q.transpose();
              FieldMatrix<IExpr> r = ed.getR();
              IASTAppendable rMatrix = Convert.matrix2List(r);
              if (rMatrix != null) {
                IASTAppendable qMatrix = Convert.matrix2List(q);
                if (qMatrix != null) {
                  return F.list(qMatrix, rMatrix);
                }
              }
              // }
              return F.NIL;
            }
          }
          if (engine.isArbitraryMode()) {
            final FieldMatrix<IExpr> matrix = Convert.list2Matrix(arg1);
            if (matrix != null) {
              engine.setTogetherMode(true);
              FieldQRDecomposition<IExpr> ed = new FieldQRDecomposition<IExpr>(matrix);
              FieldMatrix<IExpr> q = ed.getQ();
              if (Convert.matrix2List(q) != null) {
                FieldMatrix<IExpr> r = ed.getR();
                if (Convert.matrix2List(r) != null) {
                  return F.list(Convert.matrix2List(q), Convert.matrix2List(r));
                }
              }
              return F.NIL;
            }
          }
          final FieldMatrix<Complex> complexMatrix = Convert.list2ComplexMatrix(arg1);
          if (complexMatrix != null) {
            return householderQR(complexMatrix);
          }
        }

      } catch (final ClassCastException | IndexOutOfBoundsException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }

      return F.NIL;
    }

    /**
     * <code>QRDecomposition(m, Full)</code> - the square matrix <code>q</code>, whose additional
     * rows are an orthonormal basis of the orthogonal complement of the rows of the reduced
     * <code>q</code>, and <code>r</code> padded with rows of zeros.
     */
    private static @AllowNIL IExpr fullDecomposition(IExpr m, EvalEngine engine) {
      int[] dim = m.isMatrix();
      if (dim == null || dim[0] < dim[1]) {
        return F.NIL;
      }
      if (!m.isFree(x -> x.isInexactNumber(), false)) {
        IExpr qr = engine.evaluate(F.QRDecomposition(m));
        return qr.isList2() && qr.first().argSize() == dim[0] ? qr : F.NIL;
      }
      // Gram-Schmidt on the columns: the rows of q are orthonormal and r == q.m
      IExpr transposed = engine.evaluate(F.Transpose(m));
      IExpr q = engine.evaluate(F.Orthogonalize(transposed));
      if (!q.isList() || q.argSize() != dim[1]
          || ((IAST) q).exists(row -> row.isList() && ((IAST) row).forAll(IExpr::isZero))) {
        // the columns are linearly dependent
        return F.NIL;
      }
      IExpr r = engine.evaluate(F.Map(F.Function(F.Map(S.Simplify, F.Slot1)),
          LinearAlgebraUtil.dotTogether(engine, q, m)));
      IExpr complement = engine.evaluate(F.Orthogonalize(F.NullSpace(transposed)));
      if (!r.isList() || !complement.isList() || dim[1] + complement.argSize() != dim[0]) {
        return F.NIL;
      }
      IASTAppendable fullQ = ((IAST) q).copyAppendable();
      fullQ.appendArgs((IAST) complement);
      IASTAppendable fullR = ((IAST) r).copyAppendable();
      while (fullR.argSize() < dim[0]) {
        fullR.append(F.constantArray(F.C0, dim[1]));
      }
      return F.list(fullQ, fullR);
    }

    /**
     * The reduced decomposition of a machine number matrix by Householder reflections, in the
     * conventions of the LAPACK routines <code>zgeqr2</code> and <code>zung2r</code>: a column
     * which has only zeros below the diagonal (and a real diagonal entry) is not reflected. The
     * rows of <code>q</code> are the conjugated first <code>Min(m, n)</code> columns of the unitary
     * factor, <code>r</code> has <code>Min(m, n)</code> rows.
     */
    private static IAST householderQR(FieldMatrix<Complex> matrix) {
      final int m = matrix.getRowDimension();
      final int n = matrix.getColumnDimension();
      final int k = Math.min(m, n);
      Complex[][] a = matrix.getData();
      Complex[] tau = new Complex[k];
      for (int j = 0; j < k; j++) {
        Complex alpha = a[j][j];
        double xnorm = 0.0;
        for (int i = j + 1; i < m; i++) {
          xnorm = Math.hypot(xnorm, Math.hypot(a[i][j].getReal(), a[i][j].getImaginary()));
        }
        if (xnorm == 0.0 && alpha.getImaginary() == 0.0) {
          tau[j] = Complex.ZERO;
          continue;
        }
        double beta =
            -Math.copySign(Math.hypot(Math.hypot(alpha.getReal(), alpha.getImaginary()), xnorm),
                alpha.getReal());
        tau[j] = new Complex((beta - alpha.getReal()) / beta, -alpha.getImaginary() / beta);
        Complex scale = Complex.ONE.divide(alpha.subtract(beta));
        for (int i = j + 1; i < m; i++) {
          a[i][j] = a[i][j].multiply(scale);
        }
        a[j][j] = Complex.ONE;
        // apply the conjugated reflection to the remaining columns
        Complex conjTau = tau[j].conjugate();
        for (int c = j + 1; c < n; c++) {
          Complex w = Complex.ZERO;
          for (int i = j; i < m; i++) {
            w = w.add(a[i][j].conjugate().multiply(a[i][c]));
          }
          w = w.multiply(conjTau);
          for (int i = j; i < m; i++) {
            a[i][c] = a[i][c].subtract(a[i][j].multiply(w));
          }
        }
        a[j][j] = new Complex(beta);
      }
      // the first k columns of the product of the reflections
      Complex[][] q = new Complex[m][k];
      for (int i = 0; i < m; i++) {
        for (int c = 0; c < k; c++) {
          q[i][c] = i == c ? Complex.ONE : Complex.ZERO;
        }
      }
      for (int j = k - 1; j >= 0; j--) {
        if (tau[j].isZero()) {
          continue;
        }
        for (int c = 0; c < k; c++) {
          // v = {1, a[j+1][j], ..., a[m-1][j]}
          Complex w = q[j][c];
          for (int i = j + 1; i < m; i++) {
            w = w.add(a[i][j].conjugate().multiply(q[i][c]));
          }
          w = w.multiply(tau[j]);
          q[j][c] = q[j][c].subtract(w);
          for (int i = j + 1; i < m; i++) {
            q[i][c] = q[i][c].subtract(a[i][j].multiply(w));
          }
        }
      }
      return F.list(F.matrix((i, c) -> complexOrReal(q[c][i].conjugate()), k, m),
          F.matrix((i, c) -> c < i ? F.CD0 : complexOrReal(a[i][c]), k, n));
    }

    private static IExpr complexOrReal(Complex c) {
      return c.getImaginary() == 0.0 ? F.num(c.getReal()) : F.complexNum(c);
    }

    /**
     * The reduced decomposition of an exact matrix by Gram-Schmidt orthogonalization of its
     * columns: the rows of <code>q</code> are the orthonormal vectors of the linearly independent
     * columns and <code>r = Conjugate(q) . m</code> is upper triangular. A zero matrix gives the
     * first unit vector as <code>q</code>.
     *
     * @return {@link F#NIL} if a coefficient can't be decided to be zero
     */
    private static @AllowNIL IExpr exactQR(IAST matrix, int[] dim, EvalEngine engine) {
      final boolean complexEntries = matrix.has(x -> x.isComplex(), false);
      final int m = dim[0];
      final int n = dim[1];
      // the orthogonal (not normalized) vectors, their squared norms and their pivot columns
      List<IExpr[]> basis = new ArrayList<IExpr[]>();
      List<IExpr> norms = new ArrayList<IExpr>();
      List<Integer> pivots = new ArrayList<Integer>();
      for (int j = 1; j <= n; j++) {
        engine.checkTimeLimit();
        final int column = j;
        IExpr[] v = new IExpr[m];
        for (int i = 0; i < m; i++) {
          v[i] = matrix.getPart(i + 1, column);
        }
        for (int b = 0; b < basis.size(); b++) {
          IExpr coefficient = engine.evaluate(F.Together(
              F.Times(conjugateDot(basis.get(b), v, engine), F.Power(norms.get(b), F.CN1))));
          for (int i = 0; i < m; i++) {
            v[i] = engine
                .evaluate(F.Together(F.Subtract(v[i], F.Times(coefficient, basis.get(b)[i]))));
          }
        }
        IExpr norm = engine.evaluate(F.Together(conjugateDot(v, v, engine)));
        if (norm.isZero()) {
          continue;
        }
        if (!norm.isNumber() && engine.evalTrue(F.PossibleZeroQ(norm))) {
          continue;
        }
        if (!norm.isNumber() && !norm.isNumericFunction(true)) {
          return F.NIL;
        }
        basis.add(v);
        norms.add(norm);
        pivots.add(column);
      }
      if (basis.isEmpty()) {
        return F.list(F.matrix((i, j) -> j == 0 ? F.C1 : F.C0, 1, m),
            F.matrix((i, j) -> F.C0, 1, n));
      }
      final int k = basis.size();
      IASTAppendable q = F.ListAlloc(k);
      IASTAppendable r = F.ListAlloc(k);
      for (int b = 0; b < k; b++) {
        final IExpr[] v = basis.get(b);
        final IExpr scale = F.Power(norms.get(b), F.CN1D2);
        // the rows of q are the conjugates of the orthonormal vectors, so that
        // matrix == ConjugateTranspose(q) . r
        q.append(F.mapRange(0, m, i -> engine.evaluate(complexEntries //
            ? F.Conjugate(F.Times(scale, v[i]))
            : F.Times(scale, v[i]))));
        final int pivot = pivots.get(b);
        r.append(F.mapRange(1, n + 1, j -> {
          if (j < pivot) {
            return F.C0;
          }
          IExpr[] c = new IExpr[m];
          for (int i = 0; i < m; i++) {
            c[i] = matrix.getPart(i + 1, j);
          }
          return engine.evaluate(F.Times(scale, F.Together(conjugateDot(v, c, engine))));
        }));
      }
      return F.list(q, r);
    }

    /** <code>Conjugate(u) . v</code> */
    private static IExpr conjugateDot(IExpr[] u, IExpr[] v, EvalEngine engine) {
      IASTAppendable sum = F.PlusAlloc(u.length);
      for (int i = 0; i < u.length; i++) {
        sum.append(F.Times(F.Conjugate(u[i]), v[i]));
      }
      return engine.evaluate(sum);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
    // @Override
    // public IExpr matrixEval(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
    // return F.NIL;
    // }

    // @Override
    // public IAST realMatrixEval(RealMatrix matrix) {
    // org.hipparchus.linear.QRDecomposition ed = new
    // org.hipparchus.linear.QRDecomposition(matrix);
    // RealMatrix q = ed.getQ();
    // RealMatrix r = ed.getR();
    // IASTMutable qMatrix = Convert.realMatrix2List(q);
    // if (qMatrix != null) {
    // IASTMutable rMatrix = Convert.realMatrix2List(r);
    // if (rMatrix != null) {
    // return F.list(qMatrix, rMatrix);
    // }
    // }
    // return F.NIL;
    // }
  }


  private static class RiccatiSolve extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().argSize() == 2 && ast.arg1().isListOfMatrices() && //
          ast.arg2().argSize() == 2 && ast.arg2().isListOfMatrices()) {
        try {
          IAST list1 = (IAST) ast.arg1();
          IAST list2 = (IAST) ast.arg2();
          RealMatrix A = list1.arg1().toRealMatrix();
          if (A != null) {
            RealMatrix B = list1.arg2().toRealMatrix();
            if (B != null) {
              RealMatrix Q = list2.arg1().toRealMatrix();
              if (Q != null) {
                RealMatrix R = list2.arg2().toRealMatrix();
                if (R != null) {
                  final int n = A.getRowDimension();
                  final int m = R.getRowDimension();
                  if (A.getColumnDimension() != n || B.getRowDimension() != n
                      || B.getColumnDimension() != m || Q.getRowDimension() != n
                      || Q.getColumnDimension() != n || R.getColumnDimension() != m) {
                    return Errors.printMessage(ast.topHead(), "error",
                        F.List("the dimensions of the matrices don't match"), engine);
                  }
                  RealMatrix result = ContinuousRiccatiSolver.solve(A, B, Q, R);
                  if (A.getRowDimension() <= EXACT_RICCATI_MAX_STATES
                      && ast.isFree(x -> x.isInexactNumber(), false)) {
                    IExpr exact = TimeLimits.callOrNil(engine,
                        () -> exactRiccati(list1, list2, result, engine), EXACT_RICCATI_MILLIS);
                    if (exact.isPresent()) {
                      return exact;
                    }
                  }
                  return new ASTRealMatrix(result, false);
                }
              }
            }
          }
        } catch (MathRuntimeException mrex) {
          return Errors.printMessage(ast.topHead(), mrex, engine);
        } catch (NoSolutionException nse) {
          return Errors.printMessage(ast.topHead(), "error",
              F.List("the Riccati equation has no stabilizing solution"), engine);
        }
      }
      return F.NIL;
    }

    /** The largest number of states for which the exact solution is tried. */
    private static final int EXACT_RICCATI_MAX_STATES = 3;

    private static final long EXACT_RICCATI_MILLIS = 5000;

    /**
     * The exact stabilizing solution <code>X = V2.Inverse(V1)</code> of the Riccati equation, where
     * the columns of <code>{{V1}, {V2}}</code> are the eigenvectors of the Hamiltonian matrix
     * <code>{{a, -b.Inverse(r).b^T}, {-q, -a^T}}</code> to the eigenvalues with negative real part.
     *
     * @param numeric the numeric solution; the exact one must agree with it
     * @return <code>null</code> if there is no exact solution which agrees with
     *         <code>numeric</code>
     */
    private static IExpr exactRiccati(IAST list1, IAST list2, RealMatrix numeric,
        EvalEngine engine) {
      int n = numeric.getRowDimension();
      IExpr a = list1.arg1();
      IExpr rational = rationalRiccati(list1, list2, numeric, engine);
      if (rational != null) {
        return rational;
      }
      IExpr g = LinearAlgebraUtil.dotTogether(engine, list1.arg2(), F.Inverse(list2.arg2()),
          F.Transpose(list1.arg2()));
      IExpr h = engine.evaluate(F.unaryAST1(S.ArrayFlatten, F.list(F.list(a, F.Negate(g)),
          F.list(F.Negate(list2.arg1()), F.Negate(F.Transpose(a))))));
      IExpr eigen = engine.evaluate(F.Eigensystem(h));
      if (!eigen.isList2() || !eigen.first().isList() || !eigen.second().isList()) {
        return null;
      }
      IAST values = (IAST) eigen.first();
      IAST vectors = (IAST) eigen.second();
      IExpr[][] v1 = new IExpr[n][n];
      IExpr[][] v2 = new IExpr[n][n];
      int k = 0;
      for (int i = 1; i < values.size(); i++) {
        double re = engine.evalN(F.Re(values.get(i))).evalf();
        if (re < 0.0) {
          if (k == n || !vectors.get(i).isList() || vectors.get(i).argSize() != 2 * n) {
            return null;
          }
          IAST vector = (IAST) vectors.get(i);
          for (int r = 0; r < n; r++) {
            v1[r][k] = vector.get(r + 1);
            v2[r][k] = vector.get(n + r + 1);
          }
          k++;
        }
      }
      if (k != n) {
        return null;
      }
      if (engine.evaluate(F.PossibleZeroQ(F.Det(toList(v1)))).isTrue()) {
        // a multiple eigenvalue without independent eigenvectors
        return null;
      }
      IExpr x = LinearAlgebraUtil.dotTogether(engine, toList(v2), F.Inverse(toList(v1)));
      if (x.isMatrix(false) == null) {
        return null;
      }
      IAST result = ((IAST) x)
          .map(row -> ((IAST) row).map(e -> engine.evaluate(F.unaryAST1(S.RootReduce, e))));
      for (int r = 0; r < n; r++) {
        for (int c = 0; c < n; c++) {
          IExpr entry = result.getAST(r + 1).get(c + 1);
          IExpr value = engine.evalN(entry);
          if (!value.isReal()) {
            return null;
          }
          double expected = numeric.getEntry(r, c);
          if (Math.abs(value.evalf() - expected) > 1.0e-8 * (1.0 + Math.abs(expected))) {
            return null;
          }
        }
      }
      return result;
    }

    /**
     * The solution with the rational numbers near the numeric one.
     *
     * @return <code>null</code> if they don't solve the equation
     */
    private static IExpr rationalRiccati(IAST list1, IAST list2, RealMatrix numeric,
        EvalEngine engine) {
      final int n = numeric.getRowDimension();
      IExpr[][] entries = new IExpr[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          double value = numeric.getEntry(i, j);
          IExpr entry = engine.evaluate(
              F.Rationalize(F.num(value), F.num(1.0e-11 * (1.0 + Math.abs(value)))));
          if (!entry.isRational() || ((IRational) entry).denominator().bitLength() > 14) {
            return null;
          }
          entries[i][j] = entry;
        }
      }
      IAST x = toList(entries);
      IExpr xa = F.Dot(x, list1.arg1());
      IExpr xb = F.Dot(x, list1.arg2());
      IExpr residual = engine.evaluate(F.Plus(F.Dot(F.Transpose(list1.arg1()), x), xa,
          F.Negate(F.Dot(xb, F.Inverse(list2.arg2()), F.Dot(F.Transpose(list1.arg2()), x))),
          list2.arg1()));
      return residual.isListOfLists()
          && ((IAST) residual).forAll(row -> ((IAST) row).forAll(IExpr::isZero)) ? x : null;
    }

    private static IAST toList(IExpr[][] entries) {
      IASTAppendable result = F.ListAlloc(entries.length);
      for (IExpr[] row : entries) {
        result.append(F.List(row));
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }


  /**
   *
   *
   * <pre>
   * RowReduce(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the reduced row-echelon form of <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Row_echelon_form">Wikipedia - Row echelon form</a>
   * </ul>
   */
  public static class RowReduce extends AbstractFunctionOptionEvaluator {

    public RowReduce() {}

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      FieldMatrix<IExpr> matrix;
      boolean togetherMode = engine.isTogetherMode();
      try {
        engine.setTogetherMode(true);
        int[] dims = ast.arg1().isMatrix();
        if (dims != null) {
          matrix = Convert.list2Matrix(ast.arg1());
          if (matrix != null) {
            IExpr method = options[0];
            IExpr modulus = options[1];
            IExpr tolerance = options[2];
            IExpr zeroTest = options[3];

            // Tolerance and ZeroTest are factored into the zeroChecker
            Predicate<IExpr> zeroChecker =
                AbstractMatrix1Expr.optionZeroTest(ast, engine, zeroTest, tolerance);

            // Path 1: Modular Arithmetic
            if (modulus.isPresent() && !modulus.isZero()) {
              return rowReduceModulus(ast.arg1(), modulus, engine);
            }

            // Path 2: Division-Free (Fraction-Free) algorithm
            if (method.isString("DivisionFreeRowReduction")) {
              return divisionFreeRowReduction(matrix, zeroChecker, engine);
            }

            // Path 3: Standard ("OneStepRowReduction" / Default)
            final boolean numeric = ast.arg1().isNumericMode();
            // with the default zero test a symbolic entry which is zero, like a/(1-a)+a/(a-1), is
            // never a pivot: it must be 0, else it stays in a column the elimination skips. An
            // explicit ZeroTest only decides the pivots.
            final boolean zeroEntries = !numeric && (zeroTest.isNIL() || zeroTest == S.Automatic);
            if (zeroEntries) {
              zeroSymbolicEntries(matrix, zeroChecker);
            }
            FieldReducedRowEchelonForm fmw = new FieldReducedRowEchelonForm(matrix, zeroChecker);
            FieldMatrix<IExpr> result = fmw.getRowReducedMatrix();
            if (zeroEntries) {
              zeroSymbolicEntries(result, zeroChecker);
            }

            // FieldReducedRowEchelonForm only uses the zero-checker for pivot detection.
            // Floating-point arithmetic leaves residuals (e.g. 5.40786e-16) in entries
            // that should be exactly 0. Apply the checker to every output entry.
            if (numeric && !fmw.isScaled()) {
              final int rows = result.getRowDimension();
              final int cols = result.getColumnDimension();
              for (int i = 0; i < rows; i++) {
                for (int j = 0; j < cols; j++) {
                  IExpr entry = result.getEntry(i, j);
                  if (zeroChecker.test(entry)) {
                    result.setEntry(i, j, F.num(0.0));
                  }
                }
              }
            }
            if (AbstractMatrix1Expr.hasArbitraryPrecisionNumber(ast.arg1())) {
              exactPivotsAndZeros(result, zeroChecker);
            }
            return Convert.matrix2List(result);
          }
        }
      } catch (final ClassCastException | IndexOutOfBoundsException e) {
        return Errors.printMessage(ast.topHead(), e, engine);
      } finally {
        engine.setTogetherMode(togetherMode);
      }
      return F.NIL;
    }

    /**
     * The reduced form of a matrix of numbers with more than machine precision has exact pivots 1
     * and exact zeros: the elimination makes them so, whatever digits the arithmetic leaves. The
     * other entries keep their precision.
     */
    private static void exactPivotsAndZeros(FieldMatrix<IExpr> matrix,
        Predicate<IExpr> zeroChecker) {
      final int rows = matrix.getRowDimension();
      final int cols = matrix.getColumnDimension();
      for (int i = 0; i < rows; i++) {
        boolean pivotFound = false;
        for (int j = 0; j < cols; j++) {
          IExpr entry = matrix.getEntry(i, j);
          if (!entry.isNumber()) {
            pivotFound = true;
          } else if (entry.isZero() || zeroChecker.test(entry)) {
            matrix.setEntry(i, j, F.C0);
          } else if (!pivotFound) {
            pivotFound = true;
            if (zeroChecker.test(entry.subtract(F.C1))) {
              matrix.setEntry(i, j, F.C1);
            }
          }
        }
      }
    }

    /** Set the entries which aren't numbers but which <code>zeroChecker</code> finds zero to 0. */
    private static void zeroSymbolicEntries(FieldMatrix<IExpr> matrix,
        Predicate<IExpr> zeroChecker) {
      final int rows = matrix.getRowDimension();
      final int cols = matrix.getColumnDimension();
      for (int i = 0; i < rows; i++) {
        for (int j = 0; j < cols; j++) {
          IExpr entry = matrix.getEntry(i, j);
          if (!entry.isNumber() && zeroChecker.test(entry)) {
            matrix.setEntry(i, j, F.C0);
          }
        }
      }
    }

    /**
     * Row reduce over the integers modulo <code>modulus</code>, with the same conversion and
     * elimination as <code>MatrixRank</code>, <code>NullSpace</code> and <code>Inverse</code>.
     * Rational entries are converted with the modular inverse of their denominator.
     *
     * @return {@link F#NIL} if the modulus isn't an integer greater than 1, or an entry isn't a
     *         rational number with a denominator invertible modulo <code>modulus</code>
     */
    private static @AllowNIL IExpr rowReduceModulus(IExpr arg1, IExpr modulusValue, EvalEngine engine) {
      IInteger modulus = modulusOption(modulusValue);
      if (modulus == null) {
        return F.NIL;
      }
      IAST normal = (IAST) arg1.normal(false);
      IInteger[][] m = modularMatrix(normal, modulus);
      if (m == null) {
        return F.NIL;
      }
      if (modularRowReduce(m, modulus) == null) {
        return modularFailed(S.RowReduce, normal, modulus, engine);
      }
      IASTAppendable result = F.ListAlloc(m.length);
      for (IInteger[] row : m) {
        result.append(F.List(row));
      }
      return result;
    }

    /**
     * <code>Method -> "DivisionFreeRowReduction"</code>: fraction-free Gauss-Jordan elimination,
     * which keeps symbolic and polynomial entries polynomial until the rows are normalized.
     */
    private IASTAppendable divisionFreeRowReduction(FieldMatrix<IExpr> matrix,
        Predicate<IExpr> zeroChecker, EvalEngine engine) {
      return FractionFreeElimination.rowReduce(matrix, zeroChecker, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, ROW_REDUCE_OPTIONS, ROW_REDUCE_DEFAULTS);
    }

  }


  private static class SchurDecomposition extends HessenbergDecomposition {

    @Override
    protected @AllowNIL IAST decomposeArbitraryPrecision(IExpr matrix) {
      return ApfloatMatrices.schurDecomposition(matrix);
    }

    /** The matrices <code>{p, t}</code> of the Schur decomposition of <code>matrix</code>. */
    @Override
    protected RealMatrix[] decompose(RealMatrix matrix) {
      try {
        SchurTransformer schurTransformer = new SchurTransformer(matrix);
        RealMatrix p = schurTransformer.getP();
        RealMatrix t = schurTransformer.getT();
        if (ApfloatMatrices.reconstructs(matrix, p, t)) {
          return new RealMatrix[] {p, t};
        }
      } catch (MathRuntimeException mre) {
        // handled by the fallback below
      }
      // the machine iteration doesn't converge, or divides by zero for a matrix of zeros
      RealMatrix[] pt = ApfloatMatrices.machineRealSchur(matrix);
      if (pt == null) {
        throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED);
      }
      return pt;
    }

    /**
     * The unitary matrix <code>p</code> and the upper triangular matrix <code>t</code> with the
     * eigenvalues on its diagonal, <code>matrix == p.t.ConjugateTranspose(p)</code>.
     */
    @Override
    @SuppressWarnings("unchecked")
    protected FieldMatrix<Complex>[] decompose(FieldMatrix<Complex> matrix) {
      ComplexSchurForm form = ComplexSchurForm.of(matrix);
      return new FieldMatrix[] {form.p(), form.t()};
    }
  }


  /**
   *
   *
   * <pre>
   * SingularValueDecomposition(matrix)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * calculates the singular value decomposition for the <code>matrix</code>.
   *
   * </blockquote>
   *
   * <p>
   * 'SingularValueDecomposition' returns <code>u</code>, <code>s</code>, <code>w</code> such that
   * <code>matrix =u s v</code>, <code>u' u</code>=1, <code>v' v</code>=1, and <code>s</code> is
   * diagonal.
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href= "https://en.wikipedia.org/wiki/Singular_value_decomposition">Wikipedia: Singular
   * value decomposition</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SingularValueDecomposition({{1.5, 2.0}, {2.5, 3.0}})
   * {
   * {{0.5389535334972082,0.8423354965397538},
   *  {0.8423354965397537,-0.5389535334972083}},
   * {{4.635554529660638,0.0},
   *  {0.0,0.10786196059193007}},
   * {{0.6286775450376476,-0.7776660879615599},
   *  {0.7776660879615599,0.6286775450376476}}}
   * </pre>
   *
   * <p>
   * Symbolic SVD is not implemented, performing numerically.
   *
   * <pre>
   * &gt;&gt; SingularValueDecomposition({{3/2, 2}, {5/2, 3}})
   * {
   * {{0.5389535334972082,0.8423354965397538},
   *  {0.8423354965397537,-0.5389535334972083}},
   * {{4.635554529660638,0.0},
   *  {0.0,0.10786196059193007}},
   * {{0.6286775450376476,-0.7776660879615599},
   *  {0.7776660879615599,0.6286775450376476}}}
   * </pre>
   *
   * <p>
   * Argument {1, {2}} at position 1 is not a non-empty rectangular matrix.
   *
   * <pre>
   * &gt;&gt; SingularValueDecomposition({1, {2}})
   * SingularValueDecomposition({1, {2}})
   * </pre>
   */
  private static final class SingularValueDecomposition extends AbstractFunctionEvaluator {

    /**
     * Symbolic Singular Value Decomposition.
     *
     */
    private static class SymbolicSingularValueDecomposition {
      private final IAST matrix;
      private final EvalEngine engine;
      private final int rows;
      private final int cols;

      public SymbolicSingularValueDecomposition(final IAST matrix, final EvalEngine engine) {
        this.matrix = matrix;
        this.engine = engine;
        int[] dims = matrix.isMatrix();
        this.rows = dims[0];
        this.cols = dims[1];
      }

      private IAST createS(IAST singularValues) {
        IASTAppendable s = F.ListAlloc(rows);
        for (int i = 0; i < rows; i++) {
          IASTAppendable row = F.ListAlloc(cols);
          for (int j = 0; j < cols; j++) {
            if (i == j && i < singularValues.argSize()) {
              row.append(singularValues.get(i + 1));
            } else {
              row.append(F.C0);
            }
          }
          s.append(row);
        }
        return s;
      }

      public IAST svd() {
        IAST aTa = (IAST) LinearAlgebraUtil.dotTogether(engine, F.ConjugateTranspose(matrix),
            matrix);
        IExpr eigenSystemaTa = engine.evaluate(F.Eigensystem(aTa));
        if (!eigenSystemaTa.isList() || ((IAST) eigenSystemaTa).argSize() != 2) {
          return F.NIL;
        }

        IAST singularValuesSq = (IAST) ((IAST) eigenSystemaTa).arg1();
        IAST vRows = (IAST) ((IAST) eigenSystemaTa).arg2();

        // Orthogonalize V rows
        vRows = (IAST) engine.evaluate(F.Orthogonalize(vRows));

        // Extract eigenvalue/eigenvector pairs
        List<IExpr[]> eigenPairs = new ArrayList<>();
        for (int i = 1; i <= singularValuesSq.argSize(); i++) {
          eigenPairs.add(new IExpr[] {singularValuesSq.get(i), vRows.get(i)});
        }

        // Sort pairs: non-zeros first, descending order
        eigenPairs.sort((p1, p2) -> {
          boolean z1 = engine.evaluate(F.PossibleZeroQ(p1[0])).isTrue();
          boolean z2 = engine.evaluate(F.PossibleZeroQ(p2[0])).isTrue();
          if (z1 && !z2)
            return 1;
          if (!z1 && z2)
            return -1;
          IExpr diff = engine.evaluate(F.Subtract(p1[0], p2[0]));
          if (diff.isPositiveResult())
            return -1;
          if (diff.isNegativeResult())
            return 1;
          return 0;
        });

        // Rebuild sorted singular values and V rows
        IASTAppendable sortedSingularValuesList = F.ListAlloc(singularValuesSq.size());
        IASTAppendable sortedVRows = F.ListAlloc(vRows.size());
        for (IExpr[] pair : eigenPairs) {
          sortedSingularValuesList.append(engine.evaluate(F.Sqrt(pair[0])));
          sortedVRows.append(pair[1]);
        }

        IASTAppendable uRows = F.ListAlloc(rows);
        for (int i = 0; i < rows; i++) {
          uRows.append(F.NIL);
        }

        IntArrayList missingUIndices = new IntArrayList();

        // Calculate U vectors using the relation: u_i = A . v_i / sigma_i
        for (int i = 1; i <= rows; i++) {
          if (i <= sortedSingularValuesList.argSize()) {
            IExpr sigma = sortedSingularValuesList.get(i);
            IExpr isZero = engine.evaluate(F.PossibleZeroQ(sigma));
            if (isZero.isTrue()) {
              missingUIndices.add(i);
            } else {
              IExpr v_i = sortedVRows.get(i);
              IExpr u_i = engine.evaluate(F.Divide(LinearAlgebraUtil.dotTogether(engine, matrix,
                  v_i), sigma));
              if (!u_i.isList() || u_i.has(S.Indeterminate) || u_i.has(S.DirectedInfinity)
                  || u_i.has(S.ComplexInfinity)) {
                missingUIndices.add(i);
              } else {
                uRows.set(i, engine.evaluate(F.Simplify(u_i)));
              }
            }
          } else {
            missingUIndices.add(i);
          }
        }

        // Fill missing U rows using the NullSpace of A^T
        if (!missingUIndices.isEmpty()) {
          IExpr nullSpace = pivotNullSpace(F.ConjugateTranspose(matrix), engine);
          if (nullSpace.isList()) {
            IAST ns = (IAST) engine.evaluate(F.Orthogonalize(nullSpace));
            int nsIdx = 1;
            for (int i = 0; i < missingUIndices.size(); i++) {
              int idx = missingUIndices.getInt(i);
              if (nsIdx <= ns.argSize()) {
                uRows.set(idx, ns.get(nsIdx++));
              } else {
                IASTAppendable zeroV = F.ListAlloc(rows);
                for (int j = 0; j < rows; j++)
                  zeroV.append(F.C0);
                uRows.set(idx, zeroV);
              }
            }
          } else {
            IASTAppendable zeroV = F.ListAlloc(rows);
            for (int j = 0; j < rows; j++)
              zeroV.append(F.C0);
            for (int i = 0; i < missingUIndices.size(); i++) {
              uRows.set(missingUIndices.getInt(i), zeroV);
            }
          }
        }

        IAST sMatrix = createS(sortedSingularValuesList);
        IAST uMatrix = (IAST) engine.evaluate(F.Transpose(uRows));
        IAST vMatrix = (IAST) engine.evaluate(F.Transpose(sortedVRows));

        return F.List(uMatrix, sMatrix, vMatrix);
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      int[] dims = arg1.isMatrix();
      if (dims != null) {

        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }
        if (!ToggleFeature.EIGENSYSTEM_SYMBOLIC || engine.isNumericMode()
            || arg1.isNumericArgument(true)) {
          try {
            // arbitrary-precision numbers keep their precision
            IAST precise = ApfloatMatrices.singularValueDecomposition(arg1);
            if (precise.isPresent()) {
              return precise;
            }
            return numericSVD(arg1);
          } catch (final RuntimeException rex) {
            Errors.rethrowsInterruptException(rex);
            Errors.printMessage(S.SingularValueDecomposition, rex);
          }
        } else {
          boolean togetherMode = engine.isTogetherMode();
          try {
            engine.setTogetherMode(true);
            SymbolicSingularValueDecomposition symbolicSVD =
                new SymbolicSingularValueDecomposition((IAST) arg1, engine);
            return symbolicSVD.svd();
          } catch (final RuntimeException rex) {
            Errors.printMessage(S.SingularValueDecomposition, rex);
          } finally {
            engine.setTogetherMode(togetherMode);
          }
        }
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    private IAST numericSVD(IExpr arg1) {
      RealMatrix matrix = arg1.toRealMatrix();
      if (matrix != null) {
        final org.hipparchus.linear.SingularValueDecomposition svd =
            new org.hipparchus.linear.SingularValueDecomposition(matrix);
        final int m = matrix.getRowDimension();
        final int n = matrix.getColumnDimension();
        // the thin decomposition has p = Min(m, n) columns in u and v; extend it to the full form
        // with an m x m matrix u, an m x n matrix s and an n x n matrix v
        RealMatrix u = completeOrthonormalColumns(svd.getU(), m);
        RealMatrix v = completeOrthonormalColumns(svd.getV(), n);
        double[] singularValues = svd.getSingularValues();
        RealMatrix s = MatrixUtils.createRealMatrix(m, n);
        for (int i = 0; i < singularValues.length && i < m && i < n; i++) {
          s.setEntry(i, i, singularValues[i]);
        }
        return F.list(new ASTRealMatrix(u, false), new ASTRealMatrix(s, false),
            new ASTRealMatrix(v, false));
      }
      return F.NIL;
    }

    /**
     * Extend the orthonormal columns of <code>q</code> to an orthonormal basis of
     * <code>R^dimension</code>.
     *
     * @param q a <code>dimension x p</code> matrix with orthonormal columns
     * @param dimension the number of rows of <code>q</code>
     * @return a <code>dimension x dimension</code> orthogonal matrix whose first <code>p</code>
     *         columns are the columns of <code>q</code>
     */
    private static RealMatrix completeOrthonormalColumns(RealMatrix q, int dimension) {
      final int p = q.getColumnDimension();
      if (p >= dimension) {
        return q;
      }
      // the trailing columns of the full Q factor of q span the orthogonal complement of q's
      // columns
      RealMatrix fullQ = new org.hipparchus.linear.QRDecomposition(q).getQ();
      RealMatrix result = MatrixUtils.createRealMatrix(dimension, dimension);
      result.setSubMatrix(q.getData(), 0, 0);
      for (int j = p; j < dimension; j++) {
        result.setColumn(j, fullQ.getColumn(j));
      }
      return result;
    }
  }


  private static final class SingularValueList extends AbstractFunctionOptionEvaluator {

    /** The singular values which are not smaller than <code>tolerance</code> times the largest. */
    private static IAST dropSmallValues(IAST values, double tolerance, EvalEngine engine) {
      if (tolerance <= 0.0) {
        return values;
      }
      double largest = 0.0;
      for (int i = 1; i < values.size(); i++) {
        largest = Math.max(largest, engine.evalDouble(F.Abs(values.get(i))));
      }
      final double limit = tolerance * largest;
      return values.filter(x -> engine.evalDouble(F.Abs(x)) >= limit)[0];
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST call, final int argSize, final IExpr[] options,
        EvalEngine engine, IAST originalAST) {
      final IAST ast = argSize == call.argSize() ? call : call.copyUntil(argSize + 1);
      double tolerance = 0.0;
      if (options[0] != S.Automatic) {
        IExpr value = engine.evaluate(F.N(options[0]));
        if (!value.isReal()) {
          return F.NIL;
        }
        tolerance = value.evalf();
      }
      int[] dim = ast.arg1().isMatrix();
      if (dim != null && dim[0] > 0 && dim[1] > 0) {
        IExpr m = ast.arg1();
        IAST normal = (IAST) m.normal(false);
        if (normal.forAll(row -> ((IAST) row).forAll(IExpr::isZero))) {
          // all the singular values of a zero matrix are kept
          IExpr zero =
              normal.exists(row -> ((IAST) row).exists(IExpr::isInexactNumber)) ? F.CD0 : F.C0;
          IAST zeros = F.constantArray(zero, Math.min(dim[0], dim[1]));
          return ast.isAST2() ? takeValues(ast, zeros, zeros.argSize(), zero, engine) : zeros;
        }
        IAST precise = ApfloatMatrices.singularValues(m, false);
        if (precise.isPresent()) {
          // a real matrix of arbitrary-precision numbers keeps their precision; the values of the
          // size of the rounding error of the largest are zeros
          final IExpr largest = precise.arg1();
          final long digits = ApfloatMatrices.precision(m);
          final IExpr limit =
              engine.evaluate(F.Times(largest, singularValueCut(digits)));
          IAST values = precise
              .filter(x -> !x.isZero() && engine.evaluate(F.GreaterEqual(x, limit)).isTrue())[0];
          values = dropSmallValues(values, tolerance, engine);
          return ast.isAST2() ? takeValues(ast, values, Math.min(dim[0], dim[1]), F.CD0, engine)
              : values;
        }
        IAST machineValues =
            machineSingularValueList((IAST) m.normal(false), options[0] != S.Automatic);
        if (machineValues.isPresent()) {
          machineValues = dropSmallValues(machineValues, tolerance, engine);
          if (ast.isAST2()) {
            return takeValues(ast, machineValues, Math.min(dim[0], dim[1]), F.CD0, engine);
          }
          return machineValues;
        }
        IAST columnNorms = scatteredSingularValues(normal, engine);
        if (columnNorms.isPresent()) {
          columnNorms = dropSmallValues(columnNorms, tolerance, engine);
          return ast.isAST2()
              ? takeValues(ast, columnNorms, Math.min(dim[0], dim[1]), F.C0, engine)
              : columnNorms;
        }
        // the eigenvalues of a large exact product take too long or lose the small singular values
        // to rounding
        IExpr singularValueList = Math.min(dim[0], dim[1]) > MAX_EXACT_EIGENVALUES ? F.NIL
            : engine.evaluate(F.Sqrt(F.Eigenvalues(LinearAlgebraUtil.dotTogether(engine,
                F.ConjugateTranspose(m), m))));
        if (singularValueList.isNIL()
            || !singularValueList.isFree(x -> x.isInexactNumber(), false)) {
          IAST exact = rationalSingularValues((IAST) m.normal(false), engine);
          if (exact.isPresent()) {
            exact = dropSmallValues(exact, tolerance, engine);
            return ast.isAST2() ? takeValues(ast, exact, Math.min(dim[0], dim[1]), F.CD0, engine)
                : exact;
          }
          if (singularValueList.isNIL()) {
            singularValueList =
                engine.evaluate(F.Sqrt(F.Eigenvalues(LinearAlgebraUtil.dotTogether(engine,
                    F.ConjugateTranspose(m), m))));
          }
        }
        int vectorLength = singularValueList.isVector();
        if (vectorLength > 0 && singularValueList.isNumericFunction(true)
            && singularValueList.isFree(x -> x.isInexactNumber(), false)) {
          // the root of a square of constants: 1+Pi for Sqrt(1+2*Pi+Pi^2)
          singularValueList = ((IAST) singularValueList).map(x -> {
            if (x.isSqrt() && x.base().isPlus() && !x.base().isFree(y -> y.isSymbol(), false)) {
              final IExpr root = engine.evalQuiet(F.Sqrt(F.Factor(x.base())));
              return root.leafCount() < x.leafCount() ? root : x;
            }
            return x;
          });
        }
        if (vectorLength > 0) {
          singularValueList = dropSmallValues(
              ((IAST) singularValueList).filter(x -> keepSingularValue(x, engine))[0], tolerance,
              engine);
          int n = singularValueList.argSize();
          // all values of a zero matrix are dropped
          IExpr sorted =
              n == 0 ? F.CEmptyList : S.TakeLargestBy.of(engine, singularValueList, S.Abs, F.ZZ(n));
          if (ast.isAST2()) {
            if (!sorted.isList()) {
              return F.NIL;
            }
            IExpr zero = singularValueList.isFree(x -> x.isInexactNumber(), false) ? F.C0 : F.CD0;
            return takeValues(ast, (IAST) sorted, Math.min(dim[0], dim[1]), zero, engine);
          }
          return sorted;
        }
      }
      return F.NIL;
    }

    /**
     * The singular values selected by the second argument <code>n</code>, <code>-n</code> or
     * <code>{n}</code> from all <code>Min(rows, columns)</code> singular values, the dropped ones
     * counted as zero.
     *
     * @param ast <code>SingularValueList(m, spec)</code>
     * @param values the non-zero singular values in decreasing order
     * @param size the number of all singular values
     * @param zero the value of a zero singular value
     * @param engine the evaluation engine
     */
    private static @AllowNIL IExpr takeValues(IAST ast, IAST values, int size, IExpr zero,
        EvalEngine engine) {
      IASTAppendable all = values.copyAppendable();
      while (all.argSize() < size) {
        all.append(zero);
      }
      IExpr spec = ast.arg2();
      if (spec.isList1()) {
        int k = spec.first().toIntDefault();
        if (k >= 1 && k <= size) {
          return F.list(all.get(k));
        }
        return F.NIL;
      }
      if (spec.isAST(S.UpTo, 2)) {
        // at most k of all the values, the zero ones included
        int k = spec.first().toIntDefault();
        if (k < 0) {
          return F.NIL;
        }
        return all.copyUntil(Math.min(k, size) + 1);
      }
      int n = spec.toIntDefault();
      if (n == 0 || F.isNotPresent(n)) {
        // Positive integer (less equal 2147483647) expected at position `2` in `1`.
        return Errors.printPositionMessage(ast.topHead(), "intpm", ast, 2, engine);
      }
      if (n > 0) {
        return all.copyUntil(Math.min(n, size) + 1);
      }
      return S.Take.of(engine, all, F.ZZ(-Math.min(-n, size)));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Tolerance, S.Automatic);
    }

    /**
     * Singular values are kept only when their <code>Abs(singularValue)</code> is larger than
     * {@link Config#DEFAULT_ROOTS_CHOP_DELTA}.
     *
     * @param singularValue
     * @param engine
     * @return <code>true</code> if the value should be kept; <code>false</code> otherwise.
     */
    private boolean keepSingularValue(IExpr singularValue, EvalEngine engine) {
      double y = engine.evalDouble(F.Abs(singularValue));
      if (F.isZero(y, Config.DEFAULT_ROOTS_CHOP_DELTA)) {
        return false;
      }
      return true;
    }

    /**
     * The singular values of a real matrix with a machine number entry, from the decomposition of
     * the matrix itself: the eigenvalues of <code>Transpose(m).m</code> are their squares, and lose
     * the small ones to rounding.
     *
     * @param allValues keep the values below the rank tolerance, for the option
     *        <code>Tolerance</code>
     * A complex matrix <code>B+I*C</code> has the singular values of the real matrix
     * <code>{{B,-C},{C,B}}</code>, each of them twice.
     *
     * @return {@link F#NIL} if the matrix isn't a real or complex machine matrix
     */
    private static IAST machineSingularValueList(IAST matrix, boolean allValues) {
      if (matrix.exists(row -> ((IAST) row).exists(IExpr::isMachineNumber))) {
        double[][] doubleMatrix = matrix.toDoubleMatrix(false);
        if (doubleMatrix != null) {
          org.hipparchus.linear.SingularValueDecomposition svd =
              new org.hipparchus.linear.SingularValueDecomposition(
                  MatrixUtils.createRealMatrix(doubleMatrix));
          double[] values = allValues ? svd.getSingularValues() : machineSingularValues(svd);
          return F.mapRange(0, values.length, i -> F.num(values[i]));
        }
        double[][] embedding = realEmbedding(matrix);
        if (embedding != null) {
          org.hipparchus.linear.SingularValueDecomposition svd =
              new org.hipparchus.linear.SingularValueDecomposition(
                  MatrixUtils.createRealMatrix(embedding));
          double[] values = allValues ? svd.getSingularValues() : machineSingularValues(svd);
          // every value appears twice
          return F.mapRange(0, (values.length + 1) / 2, i -> F.num(values[2 * i]));
        }
      }
      return F.NIL;
    }

    /**
     * The real matrix <code>{{B,-C},{C,B}}</code> of a matrix <code>B+I*C</code> of numbers.
     *
     * @return <code>null</code> if an entry isn't a finite number
     */
    private static double[][] realEmbedding(IAST matrix) {
      final int rows = matrix.argSize();
      final int columns = matrix.arg1().argSize();
      double[][] result = new double[2 * rows][2 * columns];
      for (int i = 0; i < rows; i++) {
        IAST row = (IAST) matrix.get(i + 1);
        for (int j = 0; j < columns; j++) {
          IExpr x = row.get(j + 1);
          if (!x.isNumber()) {
            return null;
          }
          double re = ((INumber) x).reDoubleValue();
          double im = ((INumber) x).imDoubleValue();
          if (!Double.isFinite(re) || !Double.isFinite(im)) {
            return null;
          }
          result[i][j] = re;
          result[i][j + columns] = -im;
          result[i + rows][j] = im;
          result[i + rows][j + columns] = re;
        }
      }
      return result;
    }

    /**
     * The exact non-zero singular values of a matrix of rational numbers with at most one non-zero
     * entry in every row, or at most one in every column, such as a diagonal matrix or a
     * permutation matrix of any size: the columns (rows) are orthogonal, and their norms are the
     * singular values.
     *
     * @return {@link F#NIL} if the matrix has other entries or another structure
     */
    private static @AllowNIL IAST scatteredSingularValues(IAST matrix, EvalEngine engine) {
      final int rows = matrix.argSize();
      final int columns = matrix.first().argSize();
      final IRational[] rowSums = new IRational[rows];
      final IRational[] columnSums = new IRational[columns];
      boolean singleInRows = true;
      boolean singleInColumns = true;
      for (int i = 0; i < rows; i++) {
        engine.checkTimeLimit();
        final IAST row = (IAST) matrix.get(i + 1);
        for (int j = 0; j < columns; j++) {
          final IExpr x = row.get(j + 1);
          if (!x.isRational()) {
            return F.NIL;
          }
          if (x.isZero()) {
            continue;
          }
          singleInRows &= rowSums[i] == null;
          singleInColumns &= columnSums[j] == null;
          if (!singleInRows && !singleInColumns) {
            return F.NIL;
          }
          final IRational square = ((IRational) x).multiply((IRational) x);
          rowSums[i] = rowSums[i] == null ? square : rowSums[i].add(square);
          columnSums[j] = columnSums[j] == null ? square : columnSums[j].add(square);
        }
      }
      final IRational[] squares = Arrays.stream(singleInRows ? columnSums : rowSums)
          .filter(java.util.Objects::nonNull).toArray(IRational[]::new);
      Arrays.sort(squares, java.util.Comparator.reverseOrder());
      return F.mapRange(0, squares.length, i -> engine.evaluate(F.Sqrt(squares[i])));
    }

    /** The largest number of columns of {@link #rationalSingularValues(IAST, EvalEngine)}. */
    private static final int MAX_JACOBI_COLUMNS = 48;

    /** The largest size for which the eigenvalues of the exact product are computed first. */
    private static final int MAX_EXACT_EIGENVALUES = 12;

    /**
     * The non-zero singular values of a matrix of rational numbers as machine numbers, by a
     * one-sided Jacobi iteration in a precision which is high enough for an ill-conditioned matrix:
     * the columns are rotated until they are orthogonal, and their norms are the singular values.
     *
     * @return {@link F#NIL} if the matrix has other entries or too many columns
     */
    private static IAST rationalSingularValues(IAST matrix, EvalEngine engine) {
      int rows = matrix.argSize();
      int columns = matrix.first().argSize();
      if (Math.min(rows, columns) > MAX_JACOBI_COLUMNS
          || !matrix.forAll(row -> ((IAST) row).forAll(IExpr::isRational))) {
        return F.NIL;
      }
      // the columns of the matrix or of its transpose, so that they are not more than the rows
      boolean transpose = rows < columns;
      int n = Math.min(rows, columns);
      int m = Math.max(rows, columns);
      // a Hilbert matrix, the classic bad case, loses about 1.5 digits per column
      java.math.MathContext context = new java.math.MathContext(40 + 4 * n);
      java.math.BigDecimal[][] a = new java.math.BigDecimal[n][m];
      for (int i = 0; i < rows; i++) {
        IAST row = (IAST) matrix.get(i + 1);
        for (int j = 0; j < columns; j++) {
          IRational x = (IRational) row.get(j + 1);
          java.math.BigDecimal value = new java.math.BigDecimal(x.toBigNumerator())
              .divide(new java.math.BigDecimal(x.toBigDenominator()), context);
          if (transpose) {
            a[i][j] = value;
          } else {
            a[j][i] = value;
          }
        }
      }
      java.math.BigDecimal epsilon =
          java.math.BigDecimal.ONE.movePointLeft(context.getPrecision() / 2);
      boolean rotated = true;
      for (int sweep = 0; rotated && sweep < 100; sweep++) {
        rotated = false;
        for (int p = 0; p < n - 1; p++) {
          for (int q = p + 1; q < n; q++) {
            engine.checkTimeLimit();
            rotated |= jacobiRotation(a[p], a[q], epsilon, context);
          }
        }
      }
      java.math.BigDecimal[] norms = new java.math.BigDecimal[n];
      java.math.BigDecimal largest = java.math.BigDecimal.ZERO;
      for (int j = 0; j < n; j++) {
        norms[j] = dot(a[j], a[j], context).sqrt(context);
        largest = largest.max(norms[j]);
      }
      java.math.BigDecimal limit = largest.multiply(epsilon, context);
      Arrays.sort(norms, java.util.Comparator.reverseOrder());
      IASTAppendable result = F.ListAlloc(n);
      for (java.math.BigDecimal norm : norms) {
        if (norm.compareTo(limit) > 0) {
          result.append(F.num(norm.doubleValue()));
        }
      }
      return result;
    }

    private static java.math.BigDecimal dot(java.math.BigDecimal[] u, java.math.BigDecimal[] v,
        java.math.MathContext context) {
      java.math.BigDecimal sum = java.math.BigDecimal.ZERO;
      for (int i = 0; i < u.length; i++) {
        sum = sum.add(u[i].multiply(v[i], context), context);
      }
      return sum;
    }

    /**
     * Rotate the columns <code>u</code> and <code>v</code> so that they are orthogonal.
     *
     * @return <code>false</code> if they were orthogonal up to <code>epsilon</code>
     */
    private static boolean jacobiRotation(java.math.BigDecimal[] u, java.math.BigDecimal[] v,
        java.math.BigDecimal epsilon, java.math.MathContext context) {
      java.math.BigDecimal alpha = dot(u, u, context);
      java.math.BigDecimal beta = dot(v, v, context);
      java.math.BigDecimal gamma = dot(u, v, context);
      if (gamma.signum() == 0 || gamma.abs(context)
          .compareTo(alpha.multiply(beta, context).sqrt(context).multiply(epsilon, context)) <= 0) {
        return false;
      }
      java.math.BigDecimal zeta = beta.subtract(alpha, context)
          .divide(gamma.multiply(java.math.BigDecimal.valueOf(2L), context), context);
      java.math.BigDecimal root =
          java.math.BigDecimal.ONE.add(zeta.multiply(zeta, context), context).sqrt(context);
      java.math.BigDecimal t =
          java.math.BigDecimal.ONE.divide(zeta.abs(context).add(root, context), context);
      if (zeta.signum() < 0) {
        t = t.negate();
      }
      java.math.BigDecimal c = java.math.BigDecimal.ONE.divide(
          java.math.BigDecimal.ONE.add(t.multiply(t, context), context).sqrt(context), context);
      java.math.BigDecimal s = c.multiply(t, context);
      for (int i = 0; i < u.length; i++) {
        java.math.BigDecimal x = u[i];
        u[i] = c.multiply(x, context).subtract(s.multiply(v[i], context), context);
        v[i] = s.multiply(x, context).add(c.multiply(v[i], context), context);
      }
      return true;
    }
  }


  private static class ToeplitzMatrix extends AbstractMatrixGenerator {

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      if (ast.exists(IExpr::isSparseArray)) {
        return generate(SparseArrayExpr.withDenseArguments(ast), engine);
      }
      if (ast.isAST2()) {
        if (ast.arg1().isList() && ast.arg2().isList()) {
          IAST vector1 = (IAST) ast.arg1();
          IAST vector2 = (IAST) ast.arg2();
          int numberOfRows = vector1.argSize();
          int numberOfColumns = vector2.argSize();
          return F.matrix((i, j) -> i <= j ? vector2.get(j - i + 1) : vector1.get(i - j + 1),
              numberOfRows, numberOfColumns);
        }

        return F.NIL;
      }
      if (ast.arg1().isList()) {
        IAST vector = (IAST) ast.arg1();
        int m = vector.argSize();
        return F.matrix((i, j) -> i <= j ? vector.get(j - i + 1) : vector.get(i - j + 1), m, m);
      }


      int m = ast.arg1().toMachineInt();
      if (m < 0) {
        if (ast.arg1().isNumber()) {
          // Positive integer (less equal 2147483647) expected at position `2` in `1`.
          return Errors.printPositionMessage(S.ToeplitzMatrix, "intpm", ast, 1, engine);
        }
        return F.NIL;
      }
      return F.matrix((i, j) -> i <= j ? F.ZZ(j - i + 1) : F.ZZ(i - j + 1), m, m);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * ToPolarCoordinates({x, y})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the polar coordinates for the cartesian coordinates <code>{x, y}</code>.
   *
   * </blockquote>
   *
   * <pre>
   * ToPolarCoordinates({x, y, z})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the polar coordinates for the cartesian coordinates <code>{x, y, z}</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ToPolarCoordinates({x, y})
   * {Sqrt(x^2+y^2),ArcTan(x,y)}
   *
   * &gt;&gt; ToPolarCoordinates({x, y, z})
   * {Sqrt(x^2+y^2+z^2),ArcCos(x/Sqrt(x^2+y^2+z^2)),ArcTan(y,z)}
   * </pre>
   */
  public static class ToPolarCoordinates extends AbstractCoordinateConversion {

    @Override
    protected @AllowNIL IExpr convert(IAST vector, final IAST ast, EvalEngine engine) {
      if (vector.argSize() == 2) {
        return toPolarCoordinates(vector.arg1(), vector.arg2());
      } else if (vector.argSize() == 3) {
        return toPolarCoordinates(vector.arg1(), vector.arg2(), vector.arg3());
      }
      return F.NIL;
    }
  }


  public static class ToSphericalCoordinates extends AbstractCoordinateConversion {

    @Override
    protected @AllowNIL IExpr convert(IAST vector, final IAST ast, EvalEngine engine) {
      if (vector.argSize() == 3) {
        return toSphericalCoordinates(vector.arg1(), vector.arg2(), vector.arg3());
      }
      return F.NIL;
    }
  }

  private static class Tr extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr header = S.Plus;
      int level = -1;
      if (ast.size() > 2) {
        header = ast.arg2();
      }

      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        return SymbolicArrayFunctions.trSymbolic(arg1, engine);
      }
      try {
        final IntList dimensions =
            LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
        final int dimsSize = dimensions.size();
        if (dimsSize == 0) {
          return F.NIL;
        }

        int traceDepth = dimsSize;
        if (ast.isAST3()) {
          if (!ast.arg3().isInfinity()) {
            level = ast.arg3().toMachineInt();
            if (F.isNotPresent(level) || level <= 0) {
              return F.NIL;
            }
            traceDepth = Math.min(dimsSize, level);
          }
        }

        // determine the sum of elements with equal indices for tensors up to traceDepth
        int minLength = Integer.MAX_VALUE;
        for (int i = 0; i < traceDepth; i++) {
          if (minLength > dimensions.getInt(i)) {
            minLength = dimensions.getInt(i);
          }
        }

        if (arg1.isSparseArray()) {
          final ISparseArray tensor = (ISparseArray) arg1;
          int[] part = new int[traceDepth];
          if (header == S.Plus && traceDepth == dimsSize && tensor.getDefaultValue().equals(F.C0)) {
            final IASTAppendable sum = F.PlusAlloc(16);
            for (int d = 1; d <= minLength; d++) {
              Arrays.fill(part, d);
              final IExpr value = tensor.getIndex(part);
              if (!value.equals(F.C0)) {
                sum.append(value);
              }
            }
            return sum.oneIdentity0();
          }
          IASTMutable tr = F.astMutable(header, minLength++);
          for (int d = 1; d < minLength; d++) {
            for (int i = 0; i < traceDepth; i++) {
              part[i] = d;
            }
            tr.set(d, tensor.getIndex(part));
          }

          return tr;
        }

        final IAST tensor = (IAST) arg1.normal(false);
        int[] part = new int[traceDepth];
        IASTMutable tr = F.astMutable(header, minLength++);
        for (int d = 1; d < minLength; d++) {
          for (int i = 0; i < traceDepth; i++) {
            part[i] = d;
          }
          tr.set(d, tensor.getPart(part));
        }

        return tr;
      } catch (IllegalArgumentException iae) {
        // print message: Nonrectangular tensor encountered
        return Errors.printMessage(ast.topHead(), "rect", F.list(ast), engine);
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }


  /**
   *
   *
   * <pre>
   * Transpose(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * transposes rows and columns in the matrix <code>m</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Transpose">Wikipedia - Transpose</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Transpose({{1, 2, 3}, {4, 5, 6}})
   * {{1, 4}, {2, 5}, {3, 6}}
   * &gt;&gt; MatrixForm(%)
   * 1   4
   * 2   5
   * 3   6
   *
   * &gt;&gt; Transpose(x)
   * Transpose(x)
   * </pre>
   */
  public static class Transpose extends AbstractEvaluator {
    private static class TransposePermute {
      /** The current tensor. */
      final ITensorAccess tensor;
      /** The dimensions of the current tensor. */
      final int[] dimensions;
      final int[] dimensionsPermutated;
      final int[] originalIndices;
      /** The permutation of the result tensor */
      final int[] permutation;
      /** The position from which to extract the current element */
      int[] positions;
      private final Function<? super IExpr, ? extends IExpr> function;

      private TransposePermute(ITensorAccess tensor, int[] tensorDimensions,
          int[] dimensionsPermutated, int[] permutation, int[] originalIndices,
          Function<? super IExpr, ? extends IExpr> function) {
        this.tensor = tensor;
        this.dimensions = tensorDimensions;
        this.dimensionsPermutated = dimensionsPermutated;
        this.originalIndices = originalIndices;
        this.function = function;
        this.permutation = permutation;
        this.positions = new int[dimensions.length];
      }

      private ITensorAccess transposeRecursive() {
        return tensor.isSparseArray() //
            ? ((ISparseArray) tensor).transpose(permutation, function)
            : transposeRecursive(0, null);
      }

      /**
       * @param permutationIndex the current permutation index, which should be used to get the
       *        element from permutation array
       * @param resultList the parent list or <code>null</code> if the root-list should be created.
       * @return
       */
      private IAST transposeRecursive(int permutationIndex, IASTAppendable resultList) {
        if (permutationIndex >= permutation.length) {
          if (resultList != null) {
            IExpr part = tensor.getIndex(positions);
            if (part.isNIL()) {
              // Entry `1` in `2` is out of bounds for a permutation of length `3`.
              throw new ArgumentTypeStopException("perm2", F.List());
            }
            resultList.append(function.apply(part));
          }
        } else {
          int originalIndex = originalIndices[permutationIndex] - 1;
          int size = dimensionsPermutated[permutationIndex];
          IASTAppendable list = F.ListAlloc(size);
          if (resultList != null) {
            resultList.append(list);
          }
          for (int i = 0; i < size; i++) {
            positions[originalIndex] = i + 1;
            transposeRecursive(permutationIndex + 1, list);
          }
          return list;
        }
        return F.NIL;
      }
    }

    /**
     * 
     * @param permutationList
     * @param length the method assumes <code>length >= 2</code>
     * @param ast
     * @param engine
     * @return <code>null</code> if <code>permutationList.isList()</code> and the permutation
     *         indices could not be determined
     */
    private static int[] getPermutation(final IExpr permutationList, int length, final IAST ast,
        EvalEngine engine) {
      if (permutationList.isList()) {
        return Validate.checkListOfInts(ast, permutationList, 1, length, engine);
      } else {
        if (permutationList.isNIL()) {
          if (length > 1) {
            final int[] permutation = new int[length];
            for (int i = 0; i < length; i++) {
              permutation[i] = i + 1;
            }
            permutation[0] = 2;
            permutation[1] = 1;
            return permutation;
          }
        }
      }
      return null;
    }



    /**
     * Transpose an association of associations with the same keys in the same order:
     * <code>&lt;|a-&gt;&lt;|x-&gt;1,y-&gt;2|&gt;,b-&gt;&lt;|x-&gt;3,y-&gt;4|&gt;|&gt;</code>
     * becomes
     * <code>&lt;|x-&gt;&lt;|a-&gt;1,b-&gt;3|&gt;,y-&gt;&lt;|a-&gt;2,b-&gt;4|&gt;|&gt;</code>.
     * Anything else gives the message <code>nmtx</code>.
     */
    private @AllowNIL IExpr transposeAssociation(IAssociation assoc, IAST ast, EvalEngine engine) {
      IAST innerKeys = F.NIL;
      for (int i = 1; i < assoc.size(); i++) {
        IExpr value = assoc.get(i);
        if (!value.isAssociation()) {
          innerKeys = F.NIL;
          break;
        }
        IAST keys = ((IAssociation) value).keys();
        if (innerKeys.isNIL()) {
          innerKeys = keys;
        } else if (!innerKeys.equals(keys)) {
          innerKeys = F.NIL;
          break;
        }
      }
      if (innerKeys.isNIL()) {
        // The first two levels of `1` cannot be transposed.
        return Errors.printMessage(ast.topHead(), "nmtx", F.List(assoc), engine);
      }
      IAssociation result = F.assoc();
      for (int j = 1; j < innerKeys.size(); j++) {
        IAssociation row = F.assoc();
        for (int i = 1; i < assoc.size(); i++) {
          IExpr value = ((IAssociation) assoc.get(i)).get(j);
          row.appendRule(
              F.Rule(assoc.getRule(i).first(), isConjugate() ? F.Conjugate(value) : value));
        }
        result.appendRule(F.Rule(innerKeys.get(j), row));
      }
      return engine.evaluate(result);
    }

    /**
     * <code>{1, 2, ..., n}</code>, or the rotation of the levels of the association by an even
     * number for two levels, any number for one level.
     */
    private static boolean isIdentityPermutation(IExpr permutation, IAssociation assoc) {
      if (permutation.isInteger()) {
        return ((IInteger) permutation).isEven()
            || !assoc.exists(x -> x.isListOrAssociation());
      }
      if (!permutation.isList() || permutation.argSize() == 0) {
        return false;
      }
      IAST list = (IAST) permutation;
      for (int i = 1; i < list.size(); i++) {
        if (!list.get(i).equals(F.ZZ(i))) {
          return false;
        }
      }
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      IExpr arg2;
      if (ast.isAST2()) {
        arg2 = ast.arg2();
      } else {
        arg2 = F.NIL;
      }
      if (arg1.isNumericArray()) {
        // the transposed array keeps its type
        return NumericArrayExpr.evalNormal(ast, true, engine);
      }
      if (SymbolicArrayUtil.isArrayValued(arg1)) {
        // a symbolic array carries its own shape, so it must not reach the "not a matrix" message
        return SymbolicArrayFunctions.transposeSymbolic(arg1, arg2, isConjugate(), engine);
      }
      if (arg1.isAssociation() && isIdentityPermutation(arg2, (IAssociation) arg1)) {
        return arg1;
      }
      if (ast.isAST1() && arg1.isAssociation()) {
        return transposeAssociation((IAssociation) arg1, ast, engine);
      }
      if (ast.isAST1() && arg1.isList() && arg1.argSize() > 0
          && ((IAST) arg1).forAll(x -> x.isAssociation())) {
        // leaves a list of associations as it is
        return arg1;
      }
      // only the first two levels have to be rectangular: a ragged deeper level is not an error
      final boolean quiet = engine.isQuietMode();
      final IntArrayList dimensions;
      try {
        engine.setQuietMode(true);
        dimensions = LinearAlgebraUtil.dimensions(arg1, S.List, Integer.MAX_VALUE, false);
      } finally {
        engine.setQuietMode(quiet);
      }
      int length = dimensions.size();
      if (length < 1) {
        // Error messages inherits to S.ConjugateTranspose
        // The first two levels of `1` cannot be transposed.
        return Errors.printMessage(ast.topHead(), "nmtx", F.List(ast), engine);
      }
      if (length == 1 && arg1.isList() && ((IAST) arg1).exists(x -> x.isList())) {
        // a ragged list like {{a,b,c},{d,e}} or {{1,2},3}: the second level isn't rectangular
        // The first two levels of `1` cannot be transposed.
        return Errors.printMessage(ast.topHead(), "nmtx", F.List(arg1), engine);
      }
      if (arg2.isInteger()) {
        // Transpose(a, k) cycles the levels k positions to the right, i.e. it is
        // Transpose(a, RotateLeft(Range(ArrayDepth(a)), k))
        int k = arg2.toIntDefault();
        if (k == Integer.MIN_VALUE) {
          // Invalid permutation specification found at position `1` in `2`.
          return Errors.printPositionMessage(ast.topHead(), "permspec", ast, 2, engine);
        }
        arg2 = F.List(SymbolicArrayUtil.cyclicTransposePermutation(k, length));
      }
      if (length == 1 && arg2.isNIL() && arg1.isList() && arg1.argSize() == 0) {
        // Transpose({}) is {}: the empty list is a vector like any other, and had no permutation
        // of depth 1 to fall into, so it stayed unevaluated with a message
        return F.CEmptyList;
      }
      if (length == 1 && arg2.isNIL() && arg1.isVector() > 0) {
        IAST vector = (IAST) arg1.normal(false);
        IASTAppendable resultList = F.ListAlloc();
        resultList.append(vector, x -> transform(x));
        return resultList;
      }
      if (arg1 instanceof ITensorAccess) {
        return transpose((ITensorAccess) arg1, arg2, dimensions, x -> transform(x), ast, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    /**
     * Transform the current entry in the matrix. The default implementation simply returns the
     * input expression. For {@link ConjugateTranspose#transform(IExpr)} it returns the
     * {@link S#Conjugate} value.
     * 
     * @param expr
     */
    protected IExpr transform(final IExpr expr) {
      return expr;
    }

    /**
     * Whether this evaluator conjugates the entries as well.
     *
     * @return <code>false</code> for {@link S#Transpose}, <code>true</code> for
     *         {@link S#ConjugateTranspose}
     */
    protected boolean isConjugate() {
      return false;
    }
  }


  /**
   *
   *
   * <pre>
   * UnitVector(position)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a unit vector with element <code>1</code> at the given <code>position</code>.
   *
   * </blockquote>
   *
   * <pre>
   * UnitVector(dimension, position)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns a unit vector with dimension <code>dimension</code> and an element <code>1</code> at
   * the given <code>position</code>.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Unit_vector">Wikipedia - Unit vector</a><br>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; UnitVector(4,3)
   * {0,0,1,0}
   * </pre>
   */
  public static class UnitVector extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        int n = arg1.toMachineInt();
        if (n <= 0) {
          if (F.isNotPresent(n) && !arg1.isNumber()) {
            return F.NIL;
          }
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.UnitVector, "intpm", ast, 1, engine);
        }
        int k = ast.arg2().toMachineInt();
        if (k <= 0) {
          if (F.isNotPresent(k)) {
            return F.NIL;
          }
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.UnitVector, "intpm", ast, 2, engine);
        }

        if (k <= n) {
          IASTAppendable vector = F.mapRange(0, n, i -> F.C0);
          vector.set(k, F.C1);
          return vector;
        }
        return F.NIL;
      }

      int k = arg1.toMachineInt();
      if (k <= 0) {
        if (arg1.isNumber()) {
          // Positive machine-sized integer expected at position `2` in `1`.
          return Errors.printPositionMessage(S.UnitVector, "intpm", ast, 1, engine);
        }
        return F.NIL;
      }
      if (k == 1) {
        return F.list(F.C1, F.C0);
      }
      if (k == 2) {
        return F.list(F.C0, F.C1);
      }

      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static class UpperTriangularize extends AbstractMatrixGenerator {

    @Override
    protected IExpr generate(final IAST ast, EvalEngine engine) {
      return triangularize(ast, engine, false);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  /**
   *
   *
   * <pre>
   * VandermondeMatrix(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the square Vandermonde matrix of the elements in <code>list</code>.
   *
   * </blockquote>
   *
   * <pre>
   * VandermondeMatrix(list, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the Vandermonde matrix of the elements in <code>list</code> with <code>n</code> columns.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Vandermonde_matrix">Wikipedia - Vandermonde
   * matrix</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; VandermondeMatrix({a,b,c})
   * {{1,a,a^2},
   *  {1,b,b^2},
   *  {1,c,c^2}}
   * </pre>
   */
  private static class VandermondeMatrix extends AbstractMatrixGenerator {

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isList()) {
        final IAST list = (IAST) ast.arg1();
        final int columns = ast.isAST2() ? ast.arg2().toIntDefault() : list.argSize();
        if (columns <= 0) {
          return F.NIL;
        }
        // the k-th repetition of a node gives the k-th derivative of its row (confluent
        // Vandermonde matrix)
        final int[] order = new int[list.argSize()];
        for (int i = 1; i < list.argSize(); i++) {
          for (int k = 0; k < i; k++) {
            if (list.get(k + 1).equals(list.get(i + 1))) {
              order[i]++;
            }
          }
        }
        // the first column is 1 for each element, also for the element 0
        return F.matrix((i, j) -> {
          final int d = order[i];
          if (j < d) {
            return F.C0;
          }
          // D(x^j, {x, d}) == j!/(j-d)! * x^(j-d)
          IExpr power = j == d ? F.C1 : F.Power(list.get(i + 1), F.ZZ(j - d));
          if (d == 0) {
            return power;
          }
          java.math.BigInteger falling = java.math.BigInteger.ONE;
          for (int t = j - d + 1; t <= j; t++) {
            falling = falling.multiply(java.math.BigInteger.valueOf(t));
          }
          return F.Times(F.ZZ(falling), power);
        }, list.argSize(), columns);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }


  /**
   *
   *
   * <pre>
   * VectorAngle(u, v)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the angles between vectors <code>u</code> and <code>v</code>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; VectorAngle({1, 0}, {0, 1})
   * Pi/2
   *
   * &gt;&gt; VectorAngle({1, 2}, {3, 1})
   * Pi/4
   *
   * &gt;&gt; VectorAngle({1, 1, 0}, {1, 0, 1})
   * Pi/3
   *
   * &gt;&gt; VectorAngle({0, 1}, {0, 1})
   * 0
   * </pre>
   */
  public static class VectorAngle extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();

      int dim1 = arg1.isVector();
      int dim2 = arg2.isVector();
      if (dim1 > (-1) && dim2 > (-1)) {
        if (dim1 != dim2) {
          // The vectors `1` and `2` have different lengths.
          return Errors.printMessage(ast.topHead(), "length", F.List(arg1, arg2), engine);
        }
        if (dim1 > 0) {
          final IExpr angle = machineAngle(arg1.normal(false), arg2.normal(false));
          if (angle.isPresent()) {
            return angle;
          }
        }
        return ArcCos(Divide(Dot(arg1, F.Conjugate(arg2)), Times(Norm(arg1), Norm(arg2))));
      }
      return F.NIL;
    }

    /**
     * The angle <code>2*ArcTan(Norm(u-v)/Norm(u+v))</code> of the unit vectors <code>u, v</code> of
     * two real vectors with machine numbers. The cosine of a small angle has lost half of the
     * digits, and rounding errors can make it greater than 1.
     *
     * @return {@link F#NIL} if a vector is zero, or isn't a vector of real numbers, or if none of
     *         the numbers is a machine number
     */
    private static @AllowNIL IExpr machineAngle(IExpr a, IExpr b) {
      if (a.isFree(x -> x.isMachineNumber(), true) && b.isFree(x -> x.isMachineNumber(), true)) {
        return F.NIL;
      }
      final double[] u = unitVector(a);
      final double[] v = unitVector(b);
      if (u == null || v == null) {
        return F.NIL;
      }
      double difference = 0.0;
      double sum = 0.0;
      for (int i = 0; i < u.length; i++) {
        difference = Math.hypot(difference, u[i] - v[i]);
        sum = Math.hypot(sum, u[i] + v[i]);
      }
      return F.num(2.0 * Math.atan2(difference, sum));
    }

    /** The unit vector of a real vector, <code>null</code> if it can't be computed. */
    private static double[] unitVector(IExpr vector) {
      if (!vector.isList() || !vector.isFree(x -> x instanceof ApfloatNum, true)) {
        return null;
      }
      final IAST list = (IAST) vector;
      final double[] result = new double[list.argSize()];
      double max = 0.0;
      for (int i = 0; i < result.length; i++) {
        final IExpr entry = list.get(i + 1);
        if (!entry.isReal() && !(entry.isNumericFunction(true) && entry.isRealResult())) {
          return null;
        }
        result[i] = entry.evalfNaN();
        max = Math.max(max, Math.abs(result[i]));
      }
      if (!(max > 0.0) || !Double.isFinite(max)) {
        return null;
      }
      double norm = 0.0;
      for (int i = 0; i < result.length; i++) {
        // the squares of the scaled entries are in the range of machine numbers
        result[i] /= max;
        norm = Math.hypot(norm, result[i]);
      }
      for (int i = 0; i < result.length; i++) {
        result[i] /= norm;
      }
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }

  /**
   * The eigensystem of a square matrix of zeros: every eigenvalue is zero and the eigenvectors are
   * the unit vectors, the last one first.
   *
   * @return {@link F#NIL} if <code>arg1</code> isn't a square matrix whose entries are all zero
   */
  private static IAST zeroMatrixEigensystem(IExpr arg1) {
    int[] dim = arg1.isMatrix(false);
    if (dim == null || dim[0] != dim[1] || dim[0] == 0 || !arg1.isList()) {
      return F.NIL;
    }
    IExpr zero = F.C0;
    for (IExpr row : (IAST) arg1) {
      for (IExpr entry : (IAST) row) {
        if (!entry.isNumber() || !entry.isZero()) {
          return F.NIL;
        }
        if (entry.isInexactNumber() && !zero.isMachineNumber()) {
          zero = entry.isMachineNumber() ? F.CD0 : ((INumber) entry).re();
        }
      }
    }
    final int n = dim[0];
    final IExpr zeroElement = zero;
    final IExpr one = zero.isMachineNumber() ? F.CD1
        : zero.isExactNumber() ? F.C1
            : F.num(new Apfloat(1, EvalEngine.get().getNumericPrecision()));
    IAST values = F.constantArray(zero, n);
    IAST vectors = F.mapRange(0, n, i -> F.mapRange(0, n, j -> j == n - 1 - i ? one : zeroElement));
    return F.list(values, vectors);
  }

  /**
   * The characteristic polynomial <code>Det(matrix - variable*IdentityMatrix(n))</code>, whose
   * leading term is <code>(-variable)^n</code>.
   *
   * @return {@link F#NIL} if the matrix can't be converted
   */
  public static @AllowNIL IExpr characteristicPolynomial(int n, IAST matrix, IExpr variable) {
    // see: https://en.wikipedia.org/wiki/Faddeev%E2%80%93LeVerrier_algorithm
    GenMatrix<IExpr> genMatrix = JASConvert.list2GenMatrix(matrix, true);
    if (genMatrix != null //
        && genMatrix.ring.rows == genMatrix.ring.cols //
        && genMatrix.ring.rows > 1) {
      JASIExpr jas = new JASIExpr(variable, true);
      GenPolynomial<IExpr> charPolynomial =
          jas.getPolynomialRingFactory().charPolynomial(genMatrix);
      if ((n & 1) == 1) {
        // the recursion gives the monic Det(variable*IdentityMatrix(n) - matrix)
        charPolynomial = charPolynomial.negate();
      }
      if (charPolynomial.isZERO()) {
        // a characteristic polynomial has the leading term (-x)^n; zero is what the
        // Faddeev-LeVerrier recursion gives for the zero matrix, so the determinant is taken
        return F
            .evalExpand(F.Det(F.Subtract(matrix, F.Times(variable, F.IdentityMatrix(F.ZZ(n))))));
      }
      return F.evalExpand(jas.exprPoly2Expr(charPolynomial));
    }
    return F.NIL;
  }

  /**
   * Use cramer's rule to solve linear equations represented by a <code>2 x 3</code> augmented
   * matrix which represents the system <code>M.x == b</code>, where the columns of the <code>2 x 2
   * </code> matrix <code>M</code> are augmented by the vector <code>b</code>. This method assumes
   * that the dimensions of the matrix are already checked by the caller. See:
   * <a href="https://en.wikipedia.org/wiki/Cramer's_rule">Wikipedia Cramer's rule</a>
   *
   * @param matrix the <code>2 x 3</code> augmented matrix
   * @param quiet show no message if there is no solution
   * @param engine the evaluation engine
   * @return a list of values which solve the equations or <code>F#NIL</code>, if the equations have
   *         no solution.
   */
  public static IAST cramersRule2x3(FieldMatrix<IExpr> matrix, boolean quiet, EvalEngine engine) {
    IASTAppendable list = F.ListAlloc(2);
    // a1 * b2 - b1 * a2
    IExpr denominator = determinant2x2(matrix);
    if (denominator.isZero()) {
      if (quiet) {
        return F.NIL;
      }
      return Errors.printMessage(S.RowReduce, "Row reduced linear equations have no solution.");
    }
    // c1 * b2 - b1 * c2
    IExpr xNumerator = F.Subtract(F.Times(matrix.getEntry(0, 2), matrix.getEntry(1, 1)),
        F.Times(matrix.getEntry(0, 1), matrix.getEntry(1, 2)));
    list.append(F.Divide(xNumerator, denominator));
    // a1 * c2 - c1*a2
    IExpr yNumerator = F.Subtract(F.Times(matrix.getEntry(0, 0), matrix.getEntry(1, 2)),
        F.Times(matrix.getEntry(0, 2), matrix.getEntry(1, 0)));
    list.append(F.Divide(yNumerator, denominator));
    return list;
  }

  /**
   * Use cramer's rule to solve linear equations represented by a <code>3 x 4</code> augmented
   * matrix which represents the system <code>M.x == b</code>, where the columns of the <code>3 x 3
   * </code> matrix <code>M</code> are augmented by the vector <code>b</code>. This method assumes
   * that the dimensions of the matrix are already checked by the caller. See:
   * <a href="https://en.wikipedia.org/wiki/Cramer's_rule">Wikipedia Cramer's rule</a>
   *
   * @param matrix the <code>3 x 4</code> augmented matrix
   * @param quiet show no message if there is no solution
   * @param engine the evaluation engine
   * @return a list of values which solve the equations or <code>F#NIL</code>, if the equations have
   *         no solution.
   */
  public static IAST cramersRule3x4(FieldMatrix<IExpr> matrix, boolean quiet, EvalEngine engine) {
    IASTAppendable list = F.ListAlloc(3);
    FieldMatrix<IExpr> denominatorMatrix = matrix.getSubMatrix(0, 2, 0, 2);
    IExpr denominator = determinant3x3(denominatorMatrix);
    if (denominator.isZero()) {
      if (quiet) {
        return F.NIL;
      }
      return Errors.printMessage(S.RowReduce, "Row reduced linear equations have no solution.");
    }

    FieldMatrix<IExpr> xMatrix = denominatorMatrix.copy();
    xMatrix.setColumn(0,
        new IExpr[] {matrix.getEntry(0, 3), matrix.getEntry(1, 3), matrix.getEntry(2, 3)});
    IExpr xNumerator = determinant3x3(xMatrix);

    list.append(F.Divide(xNumerator, denominator));

    FieldMatrix<IExpr> yMatrix = denominatorMatrix.copy();
    yMatrix.setColumn(1,
        new IExpr[] {matrix.getEntry(0, 3), matrix.getEntry(1, 3), matrix.getEntry(2, 3)});
    IExpr yNumerator = determinant3x3(yMatrix);

    list.append(F.Divide(yNumerator, denominator));

    FieldMatrix<IExpr> zMatrix = denominatorMatrix.copy();
    zMatrix.setColumn(2,
        new IExpr[] {matrix.getEntry(0, 3), matrix.getEntry(1, 3), matrix.getEntry(2, 3)});
    IExpr zNumerator = determinant3x3(zMatrix);

    list.append(F.Divide(zNumerator, denominator));

    return list;
  }

  public static IExpr determinant(final FieldMatrix<IExpr> matrix) {
    return determinant(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
  }

  public static IExpr determinant(final FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
    if (isSymbolicMatrix(matrix)) {
      // Any elimination based method has to divide by a pivot. For a symbolic entry that division
      // is not exact in a ring Symja can compute in, so the quotient is either kept as a nested
      // fraction or forced through `Cancel`, which invents `Cot`/`Csc` terms and denominators that
      // the determinant does not have. The memoized Laplace expansion is division free.
      final EvalEngine engine = EvalEngine.get();
      final IExpr det = laplaceDeterminant(matrix, engine);
      if (det.isPresent()) {
        return det;
      }
      // the expansion grew past its budget: fall back to the fraction-free elimination
      return FractionFreeElimination.determinant(matrix, zeroChecker, engine);
    }
    if (matrix.getRowDimension() == 2 && matrix.getColumnDimension() == 2) {
      return determinant2x2(matrix);
    }
    if (matrix.getRowDimension() == 3 && matrix.getColumnDimension() == 3) {
      return determinant3x3(matrix);
    }
    final ColumnScaling scaling = ColumnScaling.of(matrix, zeroChecker);
    if (scaling != null) {
      // the pivots are tested relative to their columns
      return scaling.determinant(determinant(scaling.scaled(), zeroChecker));
    }
    if (zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest) {
      IExpr exact = FractionFreeElimination.determinant(matrix);
      if (exact != null) {
        return exact;
      }
    }
    return F.evalExpand(PivotedLU.of(matrix, zeroChecker).getDeterminant());
  }

  /** The size from which on the determinant of a constant matrix isn't kept expanded. */
  private static final long MAX_CONSTANT_EXPAND_LEAVES = 250;

  /**
   * Determinant of a matrix with symbolic entries, by a memoized division-free Laplace expansion.
   *
   * @param matrix a square matrix
   * @param engine the evaluation engine
   * @return {@link F#NIL} if the expansion is not applicable or grew too large
   */
  private static @AllowNIL IExpr laplaceDeterminant(final FieldMatrix<IExpr> matrix, EvalEngine engine) {
    final SymbolicDeterminant expansion = SymbolicDeterminant.create(matrix, engine);
    if (expansion == null) {
      return F.NIL;
    }
    final IExpr det = expansion.determinant();
    if (det.isNIL()) {
      return F.NIL;
    }
    final IExpr expanded = engine.evaluate(F.Expand(det));
    if (expanded.isNumericFunction(true)
        && expanded.leafCount() >= MAX_CONSTANT_EXPAND_LEAVES) {
      // a large determinant of constants which doesn't cancel is left as the shorter sum of
      // products: bringing it over one denominator multiplies the radicals of all terms
      final IExpr products = engine.evaluate(det);
      final IExpr shorter = products.leafCount() < expanded.leafCount() ? products : expanded;
      // one which may be zero is brought over one denominator to show it
      return engine.evaluate(F.PossibleZeroQ(expanded)).isTrue()
          ? engine.evaluate(F.Together(shorter))
          : shorter;
    }
    if (hasDenominator(matrix, engine)) {
      // the entries carry denominators, so the expansion is a sum of fractions; report the single
      // cancelled fraction instead
      return engine.evaluate(F.Together(expanded));
    }
    return expanded;
  }

  /**
   * Returns <code>true</code> if at least one entry of the matrix has a denominator which is not
   * <code>1</code>. Numeric entries (including exact fractions) are ignored.
   *
   * @param matrix the matrix to inspect
   * @param engine the evaluation engine
   */
  private static boolean hasDenominator(final FieldMatrix<IExpr> matrix, EvalEngine engine) {
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        final IExpr entry = matrix.getEntry(i, j);
        if (entry.isPlusTimesPower() && !engine.evaluate(F.Denominator(entry)).isOne()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Returns <code>true</code> if at least one entry of the matrix is not a number (i.e. the matrix
   * has symbolic entries).
   *
   * @param matrix the square matrix to inspect
   * @return <code>true</code> if the matrix contains at least one symbolic entry
   */
  private static boolean isSymbolicMatrix(final FieldMatrix<IExpr> matrix) {
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        if (!matrix.getEntry(i, j).isNumber()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Get the determinant of a <code>2 x 2</code> matrix. This method assumes that the dimensions of
   * the matrix are already checked by the caller.
   *
   * @param matrix a 2x2 matrix
   */
  public static IExpr determinant2x2(final FieldMatrix<IExpr> matrix) {
    // 2x2 matrix
    IExpr[] row1 = matrix.getRow(0);
    IExpr[] row2 = matrix.getRow(1);
    return F.evalExpand(row1[0].times(row2[1]).subtract(row1[1].times(row2[0])));
  }

  /**
   * Get the determinant of a <code>3 x 3</code> matrix. This method assumes that the dimensions of
   * the matrix are already checked by the caller.
   *
   * @param matrix a 3x3 matrix
   * @return the expression for the determinant
   */
  public static IExpr determinant3x3(final FieldMatrix<IExpr> matrix) {
    // 3x3 matrix
    IExpr[] row1 = matrix.getRow(0);
    IExpr[] row2 = matrix.getRow(1);
    IExpr[] row3 = matrix.getRow(2);
    return F.evalExpand(row1[0].times(row2[1].times(row3[2]))
        .subtract((row1[0].times(row2[2].times(row3[1]))))
        .subtract((row1[1].times(row2[0].times(row3[2]))))
        .plus((row1[1].times(row2[2].times(row3[0])))).plus((row1[2].times(row2[0].times(row3[1]))))
        .subtract((row1[2].times(row2[1].times(row3[0])))));
  }

  /**
   * Create a diagonal matrix from <code>valueArray[0]</code> (non-diagonal elements) and <code>
   * valueArray[1]</code> (diagonal elements).
   *
   * @param valueArray 2 values for non-diagonal and diagonal elements of the matrix.
   * @param dimension of the square matrix
   * @return the diagonal matrix
   */
  private static IAST diagonalMatrix(final IExpr[] valueArray, int dimension) {
    final int[] indexArray = new int[2];
    indexArray[0] = dimension;
    indexArray[1] = dimension;
    final IndexTableGenerator generator =
        new IndexTableGenerator(indexArray, S.List, new IndexFunctionDiagonal(valueArray));
    final IAST matrix = (IAST) generator.table();
    // because the rows can contain sub lists the IAST.IS_MATRIX flag cannot be set directly.
    // isMatrix() must be used!
    matrix.isMatrix(true);
    return matrix;
  }

  public static IAST eigensystemSymbolic(final IAST ast, IExpr arg1, int maxValues,
      boolean onlyEigenvalues, EvalEngine engine) {
    ISymbol x = F.Dummy("x");
    int[] dimensions = Convert.checkNonEmptySquareMatrix(ast.topHead(), arg1);
    if (dimensions != null) {
      IAST matrix = (IAST) arg1.normal(false);
      int n = dimensions[0];
      if ((n <= RationalEigensystem.MAX_DIMENSION
          || (maxValues > 0 && n <= RationalEigensystem.MAX_DIMENSION_SELECTED))
          && matrix.forAll(row -> row.isList() && ((IAST) row).forAll(IExpr::isRational))) {
        // a matrix of rational numbers: radicals only for factors of degree 1 or 2 of the
        // characteristic polynomial, Root objects for the others
        IAST rational =
            new RationalEigensystem(matrix, n, engine).eigensystem(maxValues, onlyEigenvalues);
        if (rational.isPresent()) {
          return rational;
        }
      }

      // 1. Calculate the Characteristic Polynomial and extract roots
      IExpr characteristicPolynomial = characteristicPolynomial(n, matrix, x);
      if (characteristicPolynomial.isPolynomial(x)) {
        // IExpr eigenValues =
        // RootsFunctions.roots(characteristicPolynomial, false, F.List(x), false, true, engine);

        // Factor first to avoid Cardano/cubic formula for factorable polynomials
        IExpr eigenValues = rootsFromFactoredCharPoly(characteristicPolynomial, x, engine);

        if (eigenValues.isList()) {
          IAST roots = (IAST) eigenValues;

          // 2. Tally roots to accurately determine algebraic multiplicities
          java.util.Map<IExpr, Integer> rootCounts = new java.util.HashMap<>();
          IASTAppendable uniqueRoots = F.ListAlloc();
          for (int i = 1; i <= roots.argSize(); i++) {
            IExpr root = roots.get(i);
            if (!rootCounts.containsKey(root)) {
              uniqueRoots.append(root);
            }
            rootCounts.put(root, rootCounts.getOrDefault(root, 0) + 1);
          }

          IAST sortFunction = numericEigenvaluesFirst(uniqueRoots, engine);
          IExpr sortedExpr = F.NIL;
          if (sortFunction.isPresent()) {
            sortedExpr = engine.evaluate(sortFunction);
            if (!sortedExpr.isList()) {
              sortedExpr = F.NIL;
            }
          }

          IAST sortedUniqueRoots;
          if (sortedExpr.isList()) {
            sortedUniqueRoots = (IAST) sortedExpr;
          } else {
            sortedUniqueRoots = uniqueRoots; // Graceful fallback
          }

          IASTAppendable sortedEigenvalues = F.ListAlloc(n);
          IASTAppendable eigenvectors = F.ListAlloc(n);
          IAST genericEigenvector = null;

          // 3. Evaluate NullSpace for each unique Eigenvalue in mathematically sorted order
          for (int i = 1; i <= sortedUniqueRoots.argSize(); i++) {
            IExpr lambda = sortedUniqueRoots.get(i);
            int algMult = rootCounts.get(lambda);

            // Populate the flat eigenvalue list matching the algebraic multiplicity
            for (int k = 0; k < algMult; k++) {
              sortedEigenvalues.append(lambda);
            }

            if (onlyEigenvalues) {
              continue;
            }

            if (algMult == 1 && lambda.leafCount() > LARGE_EIGENVALUE_LEAFCOUNT) {
              // the null space of A - lambda * I with a large radical eigenvalue doesn't finish:
              // the eigenvector of A - x * I for a symbolic x is evaluated at x = lambda instead
              if (genericEigenvector == null) {
                genericEigenvector = genericEigenvector(matrix, n, x, engine);
              }
              if (genericEigenvector.isPresent()) {
                eigenvectors.append(engine.evaluate(F.subst(genericEigenvector, x, lambda)));
                continue;
              }
            }
            // Compute NullSpace(A - lambda * I)
            IExpr identity = engine.evaluate(F.IdentityMatrix(n));
            IExpr aMinusLambdaI = engine.evaluate(F.Subtract(matrix, F.Times(lambda, identity)));
            IExpr nullSpace = engine.evaluate(F.NullSpace(aMinusLambdaI));

            if (nullSpace.isListOfLists()) {
              IAST nsList = (IAST) nullSpace;
              int geomMult = nsList.argSize();

              // Append up to 'algMult' independent eigenvectors
              int appended = 0;
              for (int j = 1; j <= geomMult && appended < algMult; j++) {
                eigenvectors.append(nsList.get(j));
                appended++;
              }

              // 4. Defective matrix fallback
              // If geometric multiplicity < algebraic multiplicity, pad missing slots with Zero
              // Vectors
              if (appended < algMult) {
                IASTAppendable zeroVector = F.ListAlloc(n);
                for (int j = 0; j < n; j++) {
                  zeroVector.append(F.C0);
                }
                while (appended < algMult) {
                  eigenvectors.append(zeroVector);
                  appended++;
                }
              }
            } else {
              // Graceful fallback if NullSpace evaluation fails analytically
              return F.NIL;
            }
          }

          // 5. Truncate and Format Final Output
          if (onlyEigenvalues) {
            if (maxValues >= 0 && sortedEigenvalues.argSize() > maxValues) {
              return F.list(sortedEigenvalues.copyUntil(maxValues + 1));
            }
            return F.list(sortedEigenvalues);
          }

          if (maxValues >= 0 && sortedEigenvalues.argSize() > maxValues) {
            return F.List(sortedEigenvalues.copyUntil(maxValues + 1),
                eigenvectors.copyUntil(maxValues + 1));
          }

          return F.List(sortedEigenvalues, eigenvectors);
        }
      }
    }
    return F.NIL;
  }

  /** An eigenvalue with more leaves than this gets its eigenvector from the generic one. */
  private static final int LARGE_EIGENVALUE_LEAFCOUNT = 60;

  /** The largest dimension for the generic eigenvector of a symbolic matrix. */
  private static final int MAX_GENERIC_EIGENVECTOR_DIMENSION = 4;

  /**
   * The eigenvector of <code>A - x * I</code> for a symbolic <code>x</code> which belongs to a
   * simple eigenvalue: the signed minors of the first <code>n-1</code> rows span their null space,
   * and the vector is scaled to a last non-zero entry <code>1</code>.
   *
   * @return {@link F#NIL} if the first <code>n-1</code> rows are dependent for every <code>x</code>
   *         or the matrix is too large
   */
  private static IAST genericEigenvector(IAST matrix, int n, ISymbol x, EvalEngine engine) {
    if (n < 2 || n > MAX_GENERIC_EIGENVECTOR_DIMENSION) {
      return F.NIL;
    }
    IASTAppendable vector = F.ListAlloc(n);
    for (int j = 1; j <= n; j++) {
      final int column = j;
      // the rows 1..n-1 of A - x*I without the column j
      IAST minor = F.matrix((r, c) -> {
        int col = c + 1 < column ? c + 1 : c + 2;
        IExpr entry = matrix.getPart(r + 1, col);
        return r + 1 == col ? F.Subtract(entry, x) : entry;
      }, n - 1, n - 1);
      IExpr det = engine.evaluate(F.Expand(F.Det(minor)));
      vector.append((j + n) % 2 == 0 ? det : engine.evaluate(F.Negate(det)));
    }
    int last = n;
    while (last >= 1 && engine.evalTrue(F.PossibleZeroQ(vector.get(last)))) {
      last--;
    }
    if (last < 1) {
      return F.NIL;
    }
    final int pivotIndex = last;
    final IExpr pivot = vector.get(last);
    return F.mapRange(1, n + 1, j -> j == pivotIndex ? F.C1
        : j > pivotIndex ? F.C0 : engine.evaluate(F.Together(F.Divide(vector.get(j), pivot))));
  }

  /**
   * Extracts roots of a characteristic polynomial by first attempting to Factor it. For each factor
   * f^k, roots of f are repeated k times. Falls back to direct root-finding if factoring does not
   * help.
   *
   * @param charPoly the characteristic polynomial (in variable x)
   * @param x the variable
   * @param engine the evaluation engine
   * @return a flat list of all roots, or F.NIL if root-finding failed
   */
  private static IExpr rootsFromFactoredCharPoly(IExpr charPoly, ISymbol x, EvalEngine engine) {
    IExpr factored = engine.evaluate(F.Factor(charPoly));

    // Handle case where factored IS itself a Power: e.g. (a-x)^2
    if (factored.isPower() && factored.exponent().isInteger()) {
      int exp = factored.exponent().toIntDefault(1);
      if (exp > 0) {
        IExpr base = factored.base();
        if (base.isPolynomial(x) && base.has(x, false)) {
          IExpr baseRoots = RootsFunctions.roots(base, false, F.List(x), false, true, engine);
          if (baseRoots.isList()) {
            IASTAppendable allRoots = F.ListAlloc();
            IAST rootList = (IAST) baseRoots;
            for (int rep = 0; rep < exp; rep++) {
              for (int j = 1; j <= rootList.argSize(); j++) {
                allRoots.append(rootList.get(j));
              }
            }
            if (allRoots.argSize() > 0) {
              return allRoots;
            }
          }
        }
      }
    }

    // If Factor returned a Times product, process each factor separately
    if (factored.isTimes()) {
      IASTAppendable allRoots = F.ListAlloc();
      IAST factors = (IAST) factored;
      for (int i = 1; i <= factors.argSize(); i++) {
        IExpr factor = factors.get(i);
        int multiplicity = 1;

        // Unwrap Power(f, k) — e.g. (x-2)^3
        if (factor.isPower() && factor.exponent().isInteger()) {
          int exp = factor.exponent().toIntDefault(1);
          if (exp > 0) {
            multiplicity = exp;
            factor = factor.base();
          }
        }

        // Skip pure numeric/constant factors (leading coefficients)
        if (!factor.isPolynomial(x) || !factor.has(x, false)) {
          continue;
        }

        IExpr factorRoots = RootsFunctions.roots(factor, false, F.List(x), false, true, engine);
        if (!factorRoots.isList()) {
          // This factor's roots couldn't be found — fall back to full polynomial
          return RootsFunctions.roots(charPoly, false, F.List(x), false, true, engine);
        }
        IAST rootList = (IAST) factorRoots;
        // Repeat roots according to the power of the factor
        for (int rep = 0; rep < multiplicity; rep++) {
          for (int j = 1; j <= rootList.argSize(); j++) {
            allRoots.append(rootList.get(j));
          }
        }
      }
      if (allRoots.argSize() > 0) {
        return allRoots;
      }
    }

    // Factor didn't split the polynomial (or returned same expression) — direct roots
    return RootsFunctions.roots(charPoly, false, F.List(x), false, true, engine);
  }

  public static void initialize() {
    Initializer.init();
  }

  public static FieldMatrix<IExpr> inverseMatrix(FieldMatrix<IExpr> matrix) {
    return inverseMatrix(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
  }

  public static FieldMatrix<IExpr> inverseMatrix(FieldMatrix<IExpr> matrix,
      Predicate<IExpr> zeroChecker) {
    if (isSymbolicMatrix(matrix)) {
      // division-free inverse: Inverse = adjugate / determinant, a single division per entry
      // against one common denominator, instead of the per-pivot divisions of an elimination
      final EvalEngine engine = EvalEngine.get();
      final SymbolicDeterminant expansion = SymbolicDeterminant.create(matrix, engine);
      if (expansion != null) {
        final IExpr det = expansion.determinant();
        if (det.isPresent()) {
          final IExpr expandedDet = engine.evaluate(F.Expand(det));
          if (expandedDet.isZero()) {
            // Matrix `1` is singular.
            Errors.printMessage(S.Inverse, "sing", F.list(Convert.matrix2List(matrix, false)),
                engine);
            return null;
          }
          final IExpr[][] adjugate = expansion.adjugate();
          if (adjugate != null) {
            final FieldMatrix<IExpr> result = matrix.copy();
            final int n = matrix.getRowDimension();
            for (int i = 0; i < n; i++) {
              for (int j = 0; j < n; j++) {
                final IExpr cofactor = engine.evaluate(F.Expand(adjugate[i][j]));
                result.setEntry(i, j, engine.evaluate(F.Together(F.Divide(cofactor, expandedDet))));
              }
            }
            return result;
          }
        }
      }
      // the expansion grew past its budget: fall back to the fraction-free elimination
      final IExpr det = determinant(matrix, zeroChecker);
      if (det.isZero()) {
        // Matrix `1` is singular.
        Errors.printMessage(S.Inverse, "sing", F.list(Convert.matrix2List(matrix, false)), engine);
        return null;
      }
      final FieldMatrix<IExpr> adjugate =
          FractionFreeElimination.adjugate(matrix, zeroChecker, engine);
      final int n = matrix.getRowDimension();
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          adjugate.setEntry(i, j,
              engine.evaluate(F.Together(F.Divide(adjugate.getEntry(i, j), det))));
        }
      }
      return adjugate;
    }
    final ColumnScaling scaling = ColumnScaling.of(matrix, zeroChecker);
    if (scaling != null) {
      // the pivots are tested relative to their columns
      final FieldMatrix<IExpr> inverse = numericInverse(scaling.scaled(), zeroChecker, matrix);
      return inverse == null ? null : scaling.inverse(inverse);
    }
    return numericInverse(matrix, zeroChecker, matrix);
  }

  /**
   * @param shown the matrix of the message, if it is singular
   */
  private static FieldMatrix<IExpr> numericInverse(FieldMatrix<IExpr> matrix,
      Predicate<IExpr> zeroChecker, FieldMatrix<IExpr> shown) {
    if (zeroChecker instanceof AbstractMatrix1Expr.PossibleZeroQTest) {
      FieldMatrix<IExpr> exact = FractionFreeElimination.inverse(matrix);
      if (exact != null) {
        return exact;
      }
    }
    final FieldDecompositionSolver<IExpr> solver = PivotedLU.of(matrix, zeroChecker);
    if (!solver.isNonSingular()) {
      // Matrix `1` is singular.
      Errors.printMessage(S.Inverse, "sing", F.list(Convert.matrix2List(shown, false)),
          EvalEngine.get());
      return null;
    }
    return solver.getInverse();
  }

  /**
   * Test if the matrix contains an inexact number, so that an exact result can't be computed.
   *
   * @param matrix
   * @return <code>true</code> if at least one entry is an inexact number
   */
  private static boolean isInexactMatrix(final FieldMatrix<IExpr> matrix) {
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        if (matrix.getEntry(i, j).isInexactNumber()) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Return the conjugate transpose (adjoint) <code>matrix^H</code> of the given <code>matrix</code>
   * .
   *
   * @param matrix
   * @param engine the evaluation engine
   * @return the conjugate transposed matrix
   */
  private static FieldMatrix<IExpr> conjugateTransposeMatrix(final FieldMatrix<IExpr> matrix,
      EvalEngine engine) {
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    FieldMatrix<IExpr> result = new BlockFieldMatrix<IExpr>(F.EXPR_FIELD, cols, rows);
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        result.setEntry(j, i, engine.evaluate(F.Conjugate(matrix.getEntry(i, j))));
      }
    }
    return result;
  }

  /**
   * Normalize every entry of the given <code>matrix</code> with {@link S#Together}. The entries of
   * a matrix product are built with the plain {@link IExpr} field operations, which leave nested
   * fractions unsimplified.
   *
   * @param matrix the matrix is modified in place
   * @param engine the evaluation engine
   * @return the given matrix
   */
  private static FieldMatrix<IExpr> togetherMatrix(FieldMatrix<IExpr> matrix, EvalEngine engine) {
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < cols; j++) {
        matrix.setEntry(i, j, engine.evaluate(F.Together(matrix.getEntry(i, j))));
      }
    }
    return matrix;
  }

  /**
   * Compute the Moore-Penrose pseudoinverse of the given <code>matrix</code> with exact arithmetic.
   *
   * <p>
   * For a matrix of full rank the pseudoinverse is the corresponding one-sided inverse. A rank
   * deficient matrix is split into the full rank factorization <code>A == B . C</code>, for which
   * <code>A^+ == C^H . Inverse(C . C^H) . Inverse(B^H . B) . B^H</code> holds.
   *
   * <p>
   * See: <a href="https://en.wikipedia.org/wiki/Moore%E2%80%93Penrose_inverse">Wikipedia -
   * Moore-Penrose inverse</a>
   *
   * @param matrix a matrix with exact or symbolic entries
   * @param zeroChecker check if an element is 0
   * @return <code>null</code> if the pseudoinverse couldn't be computed
   */
  public static FieldMatrix<IExpr> pseudoInverseMatrix(final FieldMatrix<IExpr> matrix,
      Predicate<IExpr> zeroChecker) {
    final EvalEngine engine = EvalEngine.get();
    final int rows = matrix.getRowDimension();
    final int cols = matrix.getColumnDimension();
    final FieldReducedRowEchelonForm ref = new FieldReducedRowEchelonForm(matrix, zeroChecker);
    final int rank = ref.getMatrixRank();
    if (rank == 0) {
      // the pseudoinverse of a zero matrix is the transposed zero matrix
      return new BlockFieldMatrix<IExpr>(F.EXPR_FIELD, cols, rows);
    }
    if (rank == rows && rank == cols) {
      return inverseMatrix(matrix, zeroChecker);
    }
    if (rank == cols) {
      // full column rank: A^+ == Inverse(A^H . A) . A^H
      final FieldMatrix<IExpr> adjoint = conjugateTransposeMatrix(matrix, engine);
      final FieldMatrix<IExpr> inverse =
          inverseMatrix(togetherMatrix(adjoint.multiply(matrix), engine), zeroChecker);
      return inverse == null ? null : togetherMatrix(inverse.multiply(adjoint), engine);
    }
    if (rank == rows) {
      // full row rank: A^+ == A^H . Inverse(A . A^H)
      final FieldMatrix<IExpr> adjoint = conjugateTransposeMatrix(matrix, engine);
      final FieldMatrix<IExpr> inverse =
          inverseMatrix(togetherMatrix(matrix.multiply(adjoint), engine), zeroChecker);
      return inverse == null ? null : togetherMatrix(adjoint.multiply(inverse), engine);
    }
    // rank deficient: build the full rank factorization `A == B . C`, where B collects the pivot
    // columns of A and C the non-zero rows of the row reduced matrix
    final FieldMatrix<IExpr> rowReduced = ref.getRowReducedMatrix();
    final FieldMatrix<IExpr> b = new BlockFieldMatrix<IExpr>(F.EXPR_FIELD, rows, rank);
    for (int i = 0; i < rank; i++) {
      int pivot = -1;
      for (int j = 0; j < cols; j++) {
        IExpr entry = rowReduced.getEntry(i, j);
        if (!entry.isZero() && !zeroChecker.test(entry)) {
          pivot = j;
          break;
        }
      }
      if (pivot < 0) {
        return null;
      }
      for (int j = 0; j < rows; j++) {
        b.setEntry(j, i, matrix.getEntry(j, pivot));
      }
    }
    final FieldMatrix<IExpr> c = rowReduced.getSubMatrix(0, rank - 1, 0, cols - 1);
    final FieldMatrix<IExpr> bAdjoint = conjugateTransposeMatrix(b, engine);
    final FieldMatrix<IExpr> cAdjoint = conjugateTransposeMatrix(c, engine);
    final FieldMatrix<IExpr> cInverse =
        inverseMatrix(togetherMatrix(c.multiply(cAdjoint), engine), zeroChecker);
    final FieldMatrix<IExpr> bInverse =
        inverseMatrix(togetherMatrix(bAdjoint.multiply(b), engine), zeroChecker);
    if (cInverse == null || bInverse == null) {
      return null;
    }
    return togetherMatrix(cAdjoint.multiply(cInverse).multiply(bInverse).multiply(bAdjoint),
        engine);
  }

  /**
   * A solution with a machine number as a component has no exact numbers as components:
   * <code>0*1.5</code> is the exact <code>0</code>, but not for a system with inexact numbers.
   */
  private static @AllowNIL IExpr machineSolution(IAST solution, EvalEngine engine) {
    if (solution.isNIL() || solution.isFree(x -> x.isMachineNumber(), false)
        || solution.isFree(x -> x.isExactNumber(), false) || !solution.forAll(
            x -> x.isNumber() || x.isList() && ((IAST) x).forAll(entry -> entry.isNumber()))) {
      return solution;
    }
    return engine.evalN(solution);
  }

  private static @AllowNIL IExpr linearSolve(LinearSolveFunctionExpr<?> linearSolveFunction,
      IExpr vectorOrMatrix, final IAST ast, EvalEngine engine) {
    if (linearSolveFunction.toData() instanceof LinearSolve.ModularSolver) {
      LinearSolve.ModularSolver solver = (LinearSolve.ModularSolver) linearSolveFunction.toData();
      return LinearSolve.linearSolveModulus(solver.matrix, vectorOrMatrix, solver.matrixDims,
          solver.modulus, engine);
    }
    int vectorSize = vectorOrMatrix.isVector();
    if (vectorSize < 1) {
      int[] dims = vectorOrMatrix.isMatrix();
      if (dims == null) {
        return F.NIL;
      }

      if (linearSolveFunction.isComplexNumeric()) {
        FieldDecompositionSolver<Complex> data =
            (FieldDecompositionSolver<Complex>) linearSolveFunction.toData();
        if (data.isNonSingular()) {
          if (dims[0] != data.getRowDimension()) {
            // Coefficient matrix and target vector or matrix do not have the same dimensions.
            return Errors.printMessage(ast.topHead(), "lslc", F.CEmptyList, engine);
          }
          final FieldMatrix<Complex> matrix = Convert.list2ComplexMatrix(vectorOrMatrix);
          if (matrix == null) {
            return F.NIL;
          }

          FieldMatrix<Complex> resultVector = data.solve(matrix);
          return Convert.complexMatrix2List(resultVector);
        }
      } else {
        long oldPrecision = engine.getNumericPrecision();
        long precision = linearSolveFunction.getNumericPrecision();
        try {
          if (precision > oldPrecision) {
            engine.setNumericPrecision(precision);
          }
          FieldDecompositionSolver<IExpr> data =
              (FieldDecompositionSolver<IExpr>) linearSolveFunction.toData();
          if (data.isNonSingular()) {
            if (dims[0] != data.getRowDimension()) {
              // Coefficient matrix and target vector or matrix do not have the same
              // dimensions.
              return Errors.printMessage(ast.topHead(), "lslc", F.CEmptyList, engine);
            }
            final FieldMatrix<IExpr> matrix = Convert.list2Matrix(vectorOrMatrix);
            if (matrix == null) {
              return F.NIL;
            }

            FieldMatrix<IExpr> resultVector = data.solve(matrix);
            return machineSolution(Convert.matrix2List(resultVector), engine);
          }
        } finally {
          engine.setNumericPrecision(oldPrecision);
        }
      }
      return F.NIL;
    }
    if (linearSolveFunction.isComplexNumeric()) {
      FieldDecompositionSolver<Complex> data =
          (FieldDecompositionSolver<Complex>) linearSolveFunction.toData();
      if (data.isNonSingular()) {
        if (vectorSize != data.getRowDimension()) {
          // Coefficient matrix and target vector or matrix do not have the same dimensions.
          return Errors.printMessage(ast.topHead(), "lslc", F.CEmptyList, engine);
        }
        final FieldVector<Complex> vector = Convert.list2ComplexVector(vectorOrMatrix);
        if (vector == null) {
          return F.NIL;
        }

        FieldVector<Complex> resultVector = data.solve(vector);
        return Convert.complexVector2List(resultVector);
      }
    } else {
      long oldPrecision = engine.getNumericPrecision();
      long precision = linearSolveFunction.getNumericPrecision();
      try {
        if (precision > oldPrecision) {
          engine.setNumericPrecision(precision);
        }
        FieldDecompositionSolver<IExpr> data =
            (FieldDecompositionSolver<IExpr>) linearSolveFunction.toData();
        if (data.isNonSingular()) {
          if (vectorSize != data.getRowDimension()) {
            // Coefficient matrix and target vector or matrix do not have the same dimensions.
            return Errors.printMessage(ast.topHead(), "lslc", F.CEmptyList, engine);
          }
          final FieldVector<IExpr> vector = Convert.list2Vector(vectorOrMatrix);
          if (vector == null) {
            return F.NIL;
          }
          FieldVector<IExpr> resultVector = data.solve(vector);
          return machineSolution(Convert.vector2List(resultVector), engine);
        }
      } finally {
        engine.setNumericPrecision(oldPrecision);
      }
    }
    return F.NIL;
  }

  /**
   * The smallest singular value which counts for numbers with <code>precision</code> digits,
   * relative to the largest one.
   */
  private static IExpr singularValueCut(long precision) {
    return F.Power(F.C10, F.ZZ(-precision));
  }

  /**
   * The null space which the pivots of a matrix show, for the matrices of {@link #pivotRank}.
   *
   * @return the basis vectors, or the unevaluated call of {@link S#NullSpace}
   */
  public static IExpr pivotNullSpace(IExpr matrix, EvalEngine engine) {
    final IExpr rows = engine.evaluate(matrix);
    if (rows.isMatrix() == null || rows.isFree(x -> x.isInexactNumber(), false)) {
      return engine.evaluate(F.NullSpace(rows));
    }
    final boolean togetherMode = engine.isTogetherMode();
    try {
      engine.setTogetherMode(true);
      final FieldMatrix<IExpr> fieldMatrix = Convert.list2Matrix(rows);
      return fieldMatrix == null ? F.NullSpace(rows)
          : NullSpace.toVectors(rows, nullSpace(fieldMatrix), engine);
    } catch (final MathRuntimeException | ClassCastException | IndexOutOfBoundsException e) {
      return F.NullSpace(rows);
    } finally {
      engine.setTogetherMode(togetherMode);
    }
  }

  /**
   * The number of pivots of a matrix. For inexact numbers this is the count of independent rows even
   * if their sizes differ much, as in <code>{{1.*^10,0},{0,1.*^-10}}</code>, while the rank
   * {@link S#MatrixRank} leaves out what is small compared with the largest singular value.
   *
   * @return a negative value if the rank isn't known
   */
  public static int pivotRank(IExpr matrix, EvalEngine engine) {
    final IExpr rows = engine.evaluate(matrix);
    if (rows.isMatrix() == null || rows.isFree(x -> x.isInexactNumber(), false)) {
      return engine.evaluate(F.MatrixRank(rows)).toIntDefault();
    }
    final IAST normal = (IAST) rows.normal(false);
    try {
      final IInteger rank = matrixRank(normal, AbstractFunctionOptionEvaluator.buildZeroChecker(
          F.MatrixRank(normal), new IExpr[] {S.Automatic, S.Automatic}, engine));
      return rank == null ? -1 : rank.toIntDefault();
    } catch (final ClassCastException | IndexOutOfBoundsException e) {
      return -1;
    }
  }

  public static IInteger matrixRank(FieldMatrix<IExpr> matrix) {
    return matrixRank(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
  }

  public static IInteger matrixRank(FieldMatrix<IExpr> matrix, Predicate<IExpr> zeroChecker) {
    FieldReducedRowEchelonForm fmw = new FieldReducedRowEchelonForm(matrix, zeroChecker);
    return F.ZZ(fmw.getMatrixRank());
  }

  /**
   * Return the rank of the given <code>matrix</code> or <code>null</code>
   * 
   * @param matrix the matrix for which the rank should be calculated
   * @return
   */
  public static IInteger matrixRank(IAST matrix) {
    return matrixRank(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
  }

  /**
   * Return the rank of the given <code>matrix</code> or <code>null</code> if the rank could not be
   * calculated.
   * 
   * @param matrix the matrix for which the rank should be calculated
   * @param zeroChecker the predicate to check for zero elements
   * @return the rank of the matrix or <code>null</code> if it could not be calculated
   */
  public static IInteger matrixRank(IAST matrix, Predicate<IExpr> zeroChecker) {
    FieldMatrix<IExpr> m = Convert.list2Matrix(matrix);
    if (m == null) {
      int[] dim = matrix.isMatrix(false);
      if (dim != null && dim[0] == 1 && dim[1] == 0) {
        return F.C0;
      }
      return null;
    }
    return matrixRank(m, zeroChecker);
  }

  /**
   * Return the null space of the given <code>matrix</code>.
   * 
   * @param matrix
   * @return <code>null</code> if the null space is trivial (only the zero vector)
   */
  public static FieldMatrix<IExpr> nullSpace(FieldMatrix<IExpr> matrix) {
    return nullSpace(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
  }

  /**
   * The null space of <code>matrix</code>, with <code>zeroChecker</code> deciding which entries are
   * zero when the pivots are chosen.
   */
  public static FieldMatrix<IExpr> nullSpace(FieldMatrix<IExpr> matrix,
      Predicate<IExpr> zeroChecker) {
    FieldReducedRowEchelonForm fmw = new FieldReducedRowEchelonForm(matrix, zeroChecker);
    return fmw.getNullSpace(F.CN1);
  }

  /**
   * Read the <code>Modulus</code> option value.
   *
   * @param option the value of the <code>Modulus</code> option
   * @return the modulus, or <code>null</code> if no modulus was given or the value isn't a positive
   *         integer
   */
  /**
   * Search the arguments of <code>ast</code> for a <code>Modulus -&gt; n</code> option rule.
   *
   * <p>
   * Used by the evaluators which don't extend
   * {@link org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator} and therefore
   * don't get an already parsed options array.
   *
   * @return the modulus, or <code>null</code> if there is none
   */
  private static IInteger ruleModulus(IAST ast, EvalEngine engine) {
    for (int i = 2; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST() && arg.first() == S.Modulus) {
        return modulusOption(engine.evaluate(arg.second()));
      }
    }
    return null;
  }

  private static IInteger modulusOption(IExpr option) {
    if (option == null || !option.isInteger()) {
      return null;
    }
    IInteger modulus = (IInteger) option;
    return modulus.isPositive() && !modulus.isOne() ? modulus : null;
  }

  /**
   * Convert a matrix into a matrix of integers in the range <code>0..modulus-1</code>. Rational
   * entries are converted with the modular inverse of their denominator.
   *
   * @param matrix a rectangular matrix
   * @param modulus a positive integer
   * @return <code>null</code> if an entry couldn't be converted
   */
  private static IInteger[][] modularMatrix(IAST matrix, IInteger modulus) {
    int rows = matrix.argSize();
    IInteger[][] result = null;
    for (int i = 1; i <= rows; i++) {
      IExpr row = matrix.get(i);
      if (!row.isList()) {
        return null;
      }
      IAST rowList = (IAST) row;
      if (result == null) {
        result = new IInteger[rows][rowList.argSize()];
      } else if (rowList.argSize() != result[0].length) {
        return null;
      }
      for (int j = 1; j <= rowList.argSize(); j++) {
        IInteger entry = modularValue(rowList.get(j), modulus);
        if (entry == null) {
          return null;
        }
        result[i - 1][j - 1] = entry;
      }
    }
    return result;
  }

  /**
   * Convert a rational number into an integer in the range <code>0..modulus-1</code>.
   *
   * @return <code>null</code> if <code>value</code> isn't rational or if its denominator isn't
   *         invertible modulo <code>modulus</code>
   */
  private static IInteger modularValue(IExpr value, IInteger modulus) {
    return value.isRational() ? ((IRational) value).modularResidue(modulus) : null;
  }

  /**
   * The multiplicative inverse of <code>value</code> modulo <code>modulus</code>.
   *
   * @return <code>null</code> if <code>value</code> isn't invertible
   */
  private static IInteger modularInverse(IInteger value, IInteger modulus) {
    try {
      if (!value.gcd(modulus).isOne()) {
        return null;
      }
      return F.ZZ(value.toBigNumerator().modInverse(modulus.toBigNumerator()));
    } catch (ArithmeticException aex) {
      return null;
    }
  }

  /**
   * Bring the matrix into reduced row echelon form over the integers modulo <code>modulus</code>.
   * The matrix is modified in place.
   *
   * <p>
   * For a prime modulus the residues form a field and the reduction always succeeds. For a
   * composite modulus a column can contain non-zero entries none of which is invertible; the
   * reduction then fails, because a Howell form would be needed instead.
   *
   * @param m the matrix, modified in place
   * @param modulus a positive integer
   * @return the indices of the pivot columns, or <code>null</code> if the reduction failed
   */
  private static int[] modularRowReduce(IInteger[][] m, IInteger modulus) {
    int rows = m.length;
    int cols = m[0].length;
    int[] pivotColumns = new int[Math.min(rows, cols)];
    int pivotRow = 0;
    for (int j = 0; j < cols && pivotRow < rows; j++) {
      int swapRow = -1;
      IInteger inverse = null;
      for (int i = pivotRow; i < rows; i++) {
        if (!m[i][j].isZero()) {
          IInteger candidate = modularInverse(m[i][j], modulus);
          if (candidate != null) {
            swapRow = i;
            inverse = candidate;
            break;
          }
        }
      }
      if (swapRow < 0) {
        for (int i = pivotRow; i < rows; i++) {
          if (!m[i][j].isZero()) {
            // a non-zero, non-invertible column can't be eliminated over Z/nZ
            return null;
          }
        }
        continue;
      }
      if (swapRow != pivotRow) {
        IInteger[] temp = m[pivotRow];
        m[pivotRow] = m[swapRow];
        m[swapRow] = temp;
      }
      for (int k = j; k < cols; k++) {
        m[pivotRow][k] = m[pivotRow][k].multiply(inverse).mod(modulus);
      }
      for (int i = 0; i < rows; i++) {
        if (i != pivotRow && !m[i][j].isZero()) {
          IInteger factor = m[i][j];
          for (int k = j; k < cols; k++) {
            m[i][k] = m[i][k].subtract(factor.multiply(m[pivotRow][k])).mod(modulus);
          }
        }
      }
      pivotColumns[pivotRow] = j;
      pivotRow++;
    }
    return Arrays.copyOf(pivotColumns, pivotRow);
  }

  /**
   * Print the message that a matrix couldn't be reduced modulo a composite number.
   *
   * @return {@link F#NIL}
   */
  private static IExpr modularFailed(ISymbol head, IExpr matrix, IInteger modulus,
      EvalEngine engine) {
    // `1` is not invertible modulo `2`.
    return Errors.printMessage(head, "ninv", F.list(matrix, modulus), engine);
  }

  /**
   * Test if an entry of a row reduced matrix is 0. Uses the same zero test as
   * {@link FieldReducedRowEchelonForm} did when it selected the pivots, because an entry which is
   * only &quot;possibly zero&quot; isn't necessarily reduced to a structural <code>0</code>.
   *
   * @param entry an entry of a row reduced matrix
   * @return <code>true</code> if the entry is 0
   */
  private static boolean isZeroEntry(IExpr entry) {
    return entry.isZero() || AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST.test(entry);
  }

  /**
   * Return the solution of the given (augmented-)matrix interpreted as a system of linear
   * equations.
   *
   * @param matrix
   * @param quiet suppress warning messages if <code>true</code>
   * @param engine the evaluation engine
   * @return {@link F#NIL} if the linear system is inconsistent and has no solution
   */
  public static IAST rowReduced2List(FieldMatrix<IExpr> matrix, boolean quiet, EvalEngine engine) {

    int rows = matrix.getRowDimension();
    int cols = matrix.getColumnDimension();
    if (rows == 2 && cols == 3) {
      IAST list = cramersRule2x3(matrix, quiet, engine);
      if (list.isPresent()) {
        return list;
      }
    } else if (rows == 3 && cols == 4) {
      IAST list = cramersRule3x4(matrix, quiet, engine);
      if (list.isPresent()) {
        return list;
      }
    }
    FieldReducedRowEchelonForm ref =
        new FieldReducedRowEchelonForm(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
    FieldMatrix<IExpr> rowReduced = ref.getRowReducedMatrix();
    // the last column of the augmented matrix contains the right hand side of the equations
    final int variables = cols - 1;
    // free variables are set to 0, so a pivot row `x[pivot] + ... == b` simply solves to `b`
    final IExpr[] solution = new IExpr[variables];
    Arrays.fill(solution, F.C0);
    for (int i = 0; i < rows; i++) {
      int pivot = -1;
      for (int j = 0; j < variables; j++) {
        if (!isZeroEntry(rowReduced.getEntry(i, j))) {
          pivot = j;
          break;
        }
      }
      if (pivot < 0) {
        // an overdetermined system has rows without a pivot; they are only solvable if `0 == 0`
        if (!isZeroEntry(rowReduced.getEntry(i, variables))) {
          if (quiet) {
            return F.NIL;
          }
          return Errors.printMessage(S.RowReduce, "Row reduced linear equations have no solution.");
        }
      } else {
        solution[pivot] = S.Together.of(engine, rowReduced.getEntry(i, variables));
      }
    }
    IASTAppendable list = F.ListAlloc(variables);
    list.appendArgs(0, variables, i -> solution[i]);
    return list;
  }

  /**
   * The number of units in the last place of the products, which the determinant of machine numbers
   * may be off for its matrix to count as singular.
   */
  private static final double SINGULAR_DETERMINANT_ULPS = 8.0;

  /**
   * Whether the coefficient matrix of the <code>2 x 3</code> or <code>3 x 4</code> augmented
   * <code>matrix</code> of machine numbers is singular: its determinant is no larger than the
   * rounding error of the products which cancel in it. <code>{{0.1, 0.3}, {0.7, 2.1}}</code> has
   * the determinant <code>2.8*10^-17</code>.
   *
   * @return <code>false</code> if an entry is no machine number or the matrix has another size
   */
  private static boolean isMachineSingular(FieldMatrix<IExpr> matrix) {
    final int n = matrix.getRowDimension();
    if ((n != 2 && n != 3) || matrix.getColumnDimension() != n + 1) {
      return false;
    }
    final double[][] a = new double[n][n];
    boolean machine = false;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        final IExpr entry = matrix.getEntry(i, j);
        if (!entry.isReal() || !(entry.isRational() || entry.isMachineNumber())) {
          return false;
        }
        machine |= entry.isMachineNumber();
        a[i][j] = entry.evalf();
      }
    }
    if (!machine) {
      return false;
    }
    double determinant;
    double size;
    if (n == 2) {
      determinant = a[0][0] * a[1][1] - a[0][1] * a[1][0];
      size = Math.abs(a[0][0] * a[1][1]) + Math.abs(a[0][1] * a[1][0]);
    } else {
      determinant = 0.0;
      size = 0.0;
      for (int j = 0; j < 3; j++) {
        // the products of the diagonals, which the determinant adds and subtracts
        double plus = a[0][j] * a[1][(j + 1) % 3] * a[2][(j + 2) % 3];
        double minus = a[0][j] * a[1][(j + 2) % 3] * a[2][(j + 1) % 3];
        determinant += plus - minus;
        size += Math.abs(plus) + Math.abs(minus);
      }
    }
    return Double.isFinite(size) && size > 0.0
        && Math.abs(determinant) <= SINGULAR_DETERMINANT_ULPS * Math.ulp(size);
  }

  /**
   * Row reduce the given (augmented-)<code>matrix</code> and append the result as rules for the
   * given <code>variableList</code>.
   *
   * @param matrix a (augmented-)matrix
   * @param listOfVariables list of variable symbols
   * @param additionalRule an additional rule which will be appended to the result; maybe
   *        {@link F#NIL}
   * @param resultList a list to which the rules should be appended
   * @param engine the evaluation engine
   * @return resultList with the appended results as list of rules
   * @see org.matheclipse.core.reflection.system.Solve
   */
  public static IASTAppendable rowReduced2RulesList(FieldMatrix<IExpr> matrix, IAST listOfVariables,
      IAST additionalRule, IASTAppendable resultList, EvalEngine engine) {
    int rows = matrix.getRowDimension();
    int cols = matrix.getColumnDimension();
    IAST smallList = null;
    // a determinant of machine numbers which is rounding noise is no divisor for Cramer's rule
    final boolean singular = isMachineSingular(matrix);
    if (!singular && rows == 2 && cols == 3) {
      smallList = cramersRule2x3(matrix, true, engine);
    } else if (!singular && rows == 3 && cols == 4) {
      smallList = cramersRule3x4(matrix, true, engine);
    }
    // A determinant of zero does not say that there is no solution: {x+y==2, x+y==2} has the
    // solutions y == 2-x and {x+y==2, x+y==3} has none, and both have the determinant 0. Cramer's
    // rule answers neither, so such a system is row reduced below, where a row 0 == c with c != 0
    // is what reports "no solution".
    if (smallList != null && smallList.isPresent()) {
      // The rule for a variable which was eliminated before this system was formed is part of the
      // answer just as much as the ones Cramer's rule produces here, and the branch below which
      // row reduces a larger system includes it. Leaving it out reported a solved variable as
      // unsolved: Solve({C(1)==0, 2*C(2)+C(3)==0, -8*C(2)-12*C(3)==1}, {C(1),C(2),C(3)}) answered
      // without mentioning C(1) at all, since eliminating C(1) leaves exactly the two by two
      // system this path is for.
      IASTAppendable rules = F.ListAlloc(smallList.argSize() + 1);
      if (additionalRule.isPresent()) {
        rules.append(additionalRule);
      }
      for (int j = 1; j < smallList.size(); j++) {
        rules.append(F.Rule(listOfVariables.get(j), engine.evaluate(smallList.get(j))));
      }
      resultList.append(rules);
      return resultList;
    }
    FieldReducedRowEchelonForm ref =
        new FieldReducedRowEchelonForm(matrix, AbstractMatrix1Expr.POSSIBLE_ZEROQ_TEST);
    FieldMatrix<IExpr> rowReduced = ref.getRowReducedMatrix();
    // a matrix of machine numbers was reduced with its columns scaled, where what the rounding
    // leaves of a zero was set to zero relative to the size of each column - so that a small
    // coefficient or right-hand side is no zero just because another column is large
    final Predicate<IExpr> isZero = ref.isScaled() ? IExpr::isZero
        : entry -> entry.isPossibleZero(true, Config.SPECIAL_FUNCTIONS_TOLERANCE);
    IASTAppendable list = F.ListAlloc(rows);
    if (additionalRule.isPresent()) {
      list.append(additionalRule);
    }
    for (int row = 0; row < rows; row++) {
      // the pivot of a row need not lie on the diagonal: a variable which no equation mentions
      // before it moves every later pivot one column along
      int pivot = -1;
      for (int col = 0; col < cols - 1; col++) {
        if (!isZero.test(rowReduced.getEntry(row, col))) {
          pivot = col;
          break;
        }
      }
      if (pivot < 0) {
        if (!isZero.test(rowReduced.getEntry(row, cols - 1))) {
          // 0 == c with c != 0: no solution
          return F.ListAlloc();
        }
        continue;
      }
      IASTAppendable plus = F.PlusAlloc(cols);
      plus.append(rowReduced.getEntry(row, cols - 1));
      boolean inexactNumbers = false;
      boolean numbers = true;
      for (int col = pivot + 1; col < cols; col++) {
        IExpr rowEntry = rowReduced.getEntry(row, col);
        numbers &= rowEntry.isNumber();
        inexactNumbers |= rowEntry.isInexactNumber();
        if (col == cols - 1 || isZero.test(rowEntry)) {
          continue;
        }
        plus.append(F.Times(rowEntry.negate(), listOfVariables.get(col + 1)));
      }
      // a row of machine numbers is the linear form itself: a common denominator would only
      // factor out a number, 0.5*(3.0-x) instead of 1.5-0.5*x
      IExpr value = numbers && inexactNumbers ? engine.evaluate(plus.oneIdentity0())
          : S.Together.of(engine, plus.oneIdentity0());
      list.append(F.Rule(listOfVariables.get(pivot + 1), value));
    }
    resultList.append(list);
    return resultList;
  }

  /**
   * The elements of a tensor for which the levels with the same number in <code>levels</code> have
   * the same index: the levels <code>{1,1}</code> give the main diagonal of a matrix.
   *
   * @param levels the 1-based level of the result for each level of the tensor
   * @param dimensions the dimensions of the result
   * @param position the position in the result; the first <code>depth</code> entries are set
   */
  private static IExpr diagonal(ITensorAccess tensor, int[] levels, int[] dimensions,
      int[] position, int depth, Function<? super IExpr, ? extends IExpr> function) {
    if (depth == dimensions.length) {
      int[] index = new int[levels.length];
      for (int i = 0; i < index.length; i++) {
        index[i] = position[levels[i] - 1];
      }
      return function.apply(tensor.getIndex(index));
    }
    IASTAppendable list = F.ListAlloc(dimensions[depth]);
    for (int i = 1; i <= dimensions[depth]; i++) {
      position[depth] = i;
      list.append(diagonal(tensor, levels, dimensions, position, depth + 1, function));
    }
    return list;
  }

  /**
   * The eigenvalues in their order: the numeric ones first, by decreasing absolute value (ties by
   * increasing real part), then the symbolic ones in canonical order. So the eigenvalues of
   * <code>{{y, 0, 0}, {0, -5, 0}, {0, 0, 3}}</code> are <code>{-5, 3, y}</code>, not the order of
   * the diagonal.
   *
   * @param values the eigenvalues
   * @param engine the evaluation engine
   * @return the sorted eigenvalues
   */
  private static IAST numericEigenvaluesFirst(IAST values, EvalEngine engine) {
    if (values.argSize() < 2) {
      return values;
    }
    IASTAppendable numeric = F.ListAlloc(values.argSize());
    IASTAppendable symbolic = F.ListAlloc(values.argSize());
    for (IExpr value : values) {
      if (value.isNumericFunction(true)) {
        numeric.append(value);
      } else {
        symbolic.append(value);
      }
    }
    Comparator<IExpr> absExprReverseComparator = new Comparators.AbsExprReverseComparator(engine);
    numeric.sortInplace(absExprReverseComparator);
    symbolic.sortInplace(Comparators.CANONICAL_COMPARATOR);
    numeric.appendArgs(symbolic);
    return numeric;
  }

  public static IExpr toPolarCoordinates(IExpr x, IExpr y) {
    return F.list(F.Sqrt(F.Plus(F.Sqr(x), F.Sqr(y))), F.ArcTan(x, y));
  }

  public static IExpr toPolarCoordinates(IExpr x, IExpr y, IExpr z) {
    IAST sqrtExpr = F.Sqrt(F.Plus(F.Sqr(x), F.Sqr(y), F.Sqr(z)));
    return F.list(sqrtExpr, F.ArcCos(F.Divide(x, sqrtExpr)), F.ArcTan(y, z));
  }

  public static IExpr toSphericalCoordinates(IExpr x, IExpr y, IExpr z) {
    IAST sqrtExpr = F.Sqrt(F.Plus(F.Sqr(x), F.Sqr(y), F.Sqr(z)));
    return F.list(sqrtExpr, //
        F.ArcTan(z, F.Sqrt(F.Plus(F.Sqr(x), F.Sqr(y)))), //
        F.ArcTan(x, y));
  }

  public static @AllowNIL IExpr transpose(final ITensorAccess tensor, final IExpr permutation,
      final IntList dimensions, Function<? super IExpr, ? extends IExpr> function, final IAST ast,
      EvalEngine engine) {
    final int length = dimensions.size();
    final int[] permutationArray = Transpose.getPermutation(permutation, length, ast, engine);
    if (permutationArray == null) {
      // Invalid permutation specification found at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "permspec", ast, 2, engine);
    }

    if (permutationArray.length != length) {
      // A permutation shorter than the tensor is not merely useless, it is unsafe:
      // TransposePermute iterates over permutation.length while its positions array is sized
      // by the tensor depth, so the untouched trailing positions stay 0 and getPart reads
      // index 0 -- the head. Transpose({{1,2},{3,4}}, {1}) returned {List, List} that way.
      // `1` is not a valid permutation.
      return Errors.printMessage(ast.topHead(), "perm", F.List(permutation), engine);
    }

    IAST dimensionsList = F.List(dimensions.toIntArray());
    ITensorAccess tensorList = tensor;
    for (int i = 0; i < permutationArray.length; i++) {
      if (permutationArray[i] > permutationArray.length) {
        // Entry `1` in `2` is out of bounds for a permutation of length `3`.
        return Errors.printMessage(ast.topHead(), "perm2",
            F.List(F.ZZ(i + 1), permutation, F.ZZ(permutationArray.length)), engine);
      }
    }
    if (Arrays.stream(permutationArray).distinct().count() < length) {
      final int levels = Arrays.stream(permutationArray).max().getAsInt();
      int[] resultDimensions = new int[levels];
      Arrays.fill(resultDimensions, -1);
      boolean unequalLengths = false;
      for (int i = 0; i < length; i++) {
        final int level = permutationArray[i] - 1;
        final int size = dimensions.getInt(i);
        unequalLengths |= resultDimensions[level] >= 0 && resultDimensions[level] != size;
        resultDimensions[level] = size;
      }
      for (int level = 0; level < levels; level++) {
        if (resultDimensions[level] < 0) {
          // Level rearrangement `1` does not specify destination for level `2`.
          return Errors.printMessage(ast.topHead(), "newdims",
              F.List(permutation, F.ZZ(level + 1)), engine);
        }
      }
      if (unequalLengths) {
        // Level rearrangement `1` would require collapsing dimensions of unequal lengths.
        return Errors.printMessage(ast.topHead(), "diagnl", F.List(permutation), engine);
      }
      if (tensor instanceof SparseArrayExpr) {
        return ((SparseArrayExpr) tensor).diagonal(permutationArray, resultDimensions, function);
      }
      return diagonal(tensor, permutationArray, resultDimensions, new int[levels], 0, function);
    }

    if (dimensions.size() == 1) {
      if (permutation.isPresent()) {
        if (permutation.isList1() && permutation.first().isOne()) {
          return tensorList;
        }
        // Entry `1` in `2` is out of bounds for a permutation of length `3`.
        return Errors.printMessage(ast.topHead(), "perm2", F.List(F.C2, permutation, F.C1), engine);
      } else {
        return tensorList;
      }
    }
    IASTMutable indices;
    IAST range = IAST.range(dimensions.size() + 1);
    int[] dimensionsPermutated;
    int[] originalIndices;
    if (permutation.isPresent()) {
      originalIndices = CombinatoricUtil.permute(range, (IAST) permutation);
      dimensionsPermutated = CombinatoricUtil.permute(dimensionsList, (IAST) permutation);
    } else {
      // start with {2,1,3,...} as default permutation
      indices = range.setAtCopy(1, range.arg2());
      indices.set(2, range.arg1());
      originalIndices = indices.toIntVector();
      dimensionsPermutated = CombinatoricUtil.permute(dimensionsList, indices);
    }
    if (dimensionsPermutated == null || originalIndices == null) {
      return F.NIL;
    }
    return new Transpose.TransposePermute(tensorList, dimensions.toIntArray(), dimensionsPermutated,
        permutationArray, originalIndices, function).transposeRecursive();
  }

  private LinearAlgebra() {}
}
