package org.matheclipse.core.reflection.system;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INum;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiRefinement;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiSolver;
import org.matheclipse.core.numerics.linalg.DiscreteRiccatiSolver.NoSolutionException;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.parser.client.ParserConfig;

/**
 *
 *
 * <pre>
 * DiscreteRiccatiSolve({a, b}, {q, r})
 * DiscreteRiccatiSolve({a, b}, {q, r, p})
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * gives the stabilizing solution <code>x</code> of the discrete-time algebraic Riccati equation
 * <code>a<sup>H</sup> x a - x - (a<sup>H</sup> x b + p) (r + b<sup>H</sup> x b)<sup>-1</sup> (b<sup>H</sup> x a + p<sup>H</sup>) + q == 0</code>
 * of the system with the state matrix <code>a</code> and the input matrix <code>b</code>, the state
 * weight <code>q</code>, the input weight <code>r</code> and the cross weight <code>p</code>.
 *
 * </blockquote>
 *
 * <p>
 * Numeric matrices with a machine number are solved in machine precision, those with
 * arbitrary-precision numbers in their least precision, by Newton steps from the machine solution.
 * Exact matrices are solved for a single state and input; larger exact systems stay unevaluated.
 */
public class DiscreteRiccatiSolve extends AbstractFunctionOptionEvaluator {

  /** The largest number of states which is solved in arbitrary precision. */
  private static final int MAX_ARBITRARY_PRECISION_ORDER = 8;

  /** The positions of the matrices <code>a, b, q, r, p</code> in the arguments. */
  private static final int[][] POSITIONS = {{1, 1}, {1, 2}, {2, 1}, {2, 2}, {2, 3}};

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    if (argSize > 2) {
      final IExpr extra = ast.get(3);
      return Errors.printMessage(S.DiscreteRiccatiSolve, "nonopt", F.list(extra, F.C2, ast),
          engine);
    }
    if (argSize < 2 || ast.arg2().isRuleAST()) {
      // the second argument is an option
      return Errors.printMessage(S.DiscreteRiccatiSolve, "argr",
          F.list(S.DiscreteRiccatiSolve, F.C2), engine);
    }
    final IExpr system = ast.arg1();
    if (!system.isList() || system.argSize() != 2) {
      return Errors.printMessage(S.DiscreteRiccatiSolve, "nargmp", F.list(system), engine);
    }
    final IExpr weights = ast.arg2();
    if (!weights.isList() || weights.argSize() < 2 || weights.argSize() > 3) {
      return Errors.printMessage(S.DiscreteRiccatiSolve, "nargmp1", F.list(weights), engine);
    }
    final IAST[] matrices = new IAST[weights.argSize() + 2];
    final IExpr[] written = new IExpr[matrices.length];
    written[0] = system.first();
    written[1] = system.second();
    for (int i = 1; i <= weights.argSize(); i++) {
      written[i + 1] = weights.getAt(i);
    }
    for (int i = 0; i < matrices.length; i++) {
      IExpr matrix = written[i].normal(false);
      int[] dimensions = matrix.isList() ? matrix.isMatrix(false) : null;
      boolean square = i != 1 && i != 4;
      if (dimensions == null || dimensions[0] == 0 || dimensions[1] == 0
          || (square && dimensions[0] != dimensions[1])) {
        return Errors.printMessage(S.DiscreteRiccatiSolve, square ? "matsq" : "matrix",
            F.list(written[i], F.List(POSITIONS[i][0], POSITIONS[i][1])), engine);
      }
      matrices[i] = (IAST) matrix;
    }
    final int n = matrices[0].argSize();
    final int m = matrices[3].argSize();
    if (matrices[1].argSize() != n) {
      return ndims(written[0], written[1], engine);
    }
    if (matrices[1].arg1().argSize() != m) {
      return ndims(written[1], written[3], engine);
    }
    if (matrices[2].argSize() != n) {
      return ndims(written[0], written[2], engine);
    }
    if (matrices.length == 5
        && (matrices[4].argSize() != n || matrices[4].arg1().argSize() != m)) {
      return ndims(written[1], written[4], engine);
    }

    boolean inexact = false;
    boolean machine = false;
    long precision = Long.MAX_VALUE;
    for (IAST matrix : matrices) {
      for (IExpr row : matrix) {
        for (IExpr entry : (IAST) row) {
          if (!entry.isNumericFunction(true)) {
            return F.NIL;
          }
          if (entry.isInexactNumber()) {
            inexact = true;
            if (entry.isMachineNumber()) {
              machine = true;
            } else if (entry instanceof INum) {
              precision = Math.min(precision, ((INum) entry).precision());
            } else if (entry instanceof IComplexNum) {
              precision = Math.min(precision, ((IComplexNum) entry).precision());
            }
          }
        }
      }
    }
    if (!inexact) {
      return exactSolution(matrices, engine);
    }

    final RealMatrix[][] parts = new RealMatrix[matrices.length][];
    boolean complex = false;
    for (int i = 0; i < matrices.length; i++) {
      parts[i] = complexParts(matrices[i], engine);
      if (parts[i] == null) {
        return F.NIL;
      }
      if (!isFinite(parts[i][0]) || !isFinite(parts[i][1])) {
        // an arbitrary-precision entry beyond the range of machine numbers
        return F.NIL;
      }
      complex |= parts[i][1].getNorm1() != 0.0;
    }
    final RealMatrix[] cross = matrices.length == 5 ? parts[4] : null;
    final RealMatrix[] x;
    try {
      if (complex) {
        x = DiscreteRiccatiSolver.solve(parts[0], parts[1], parts[2], parts[3], cross);
      } else {
        x = new RealMatrix[] {DiscreteRiccatiSolver.solve(parts[0][0], parts[1][0], parts[2][0],
            parts[3][0], cross == null ? null : cross[0])};
      }
    } catch (NoSolutionException nse) {
      return Errors.printMessage(S.DiscreteRiccatiSolve,
          nse.isOnUnitCircle() ? "ncsol" : "nosol", F.CEmptyList, engine);
    }

    if (!machine && precision > ParserConfig.MACHINE_PRECISION
        && n <= MAX_ARBITRARY_PRECISION_ORDER) {
      boolean hermitian = DiscreteRiccatiSolver.isHermitian(parts[2])
          && DiscreteRiccatiSolver.isHermitian(parts[3]);
      IExpr refined = refine(x, matrices, precision, hermitian, complex, engine);
      if (refined.isPresent()) {
        return refined;
      }
    }
    if (complex) {
      return F.matrix((i, j) -> F.complexNum(x[0].getEntry(i, j), x[1].getEntry(i, j)), n, n);
    }
    return new ASTRealMatrix(x[0], false);
  }

  private static boolean isFinite(RealMatrix m) {
    for (double[] row : m.getData()) {
      for (double value : row) {
        if (!Double.isFinite(value)) {
          return false;
        }
      }
    }
    return true;
  }

  private static @AllowNIL IAST ndims(IExpr first, IExpr second, EvalEngine engine) {
    return Errors.printMessage(S.DiscreteRiccatiSolve, "ndims", F.list(first, second), engine);
  }

  /**
   * The real and the imaginary part of a numeric matrix.
   *
   * @return <code>null</code> if an entry isn't a number
   */
  private static RealMatrix[] complexParts(IAST matrix, EvalEngine engine) {
    final int rows = matrix.argSize();
    final int columns = matrix.arg1().argSize();
    final double[][] re = new double[rows][columns];
    final double[][] im = new double[rows][columns];
    for (int i = 0; i < rows; i++) {
      IAST row = (IAST) matrix.get(i + 1);
      for (int j = 0; j < columns; j++) {
        IExpr entry = row.get(j + 1);
        if (!entry.isNumber()) {
          entry = engine.evalN(entry);
          if (!entry.isNumber()) {
            return null;
          }
        }
        re[i][j] = ((INumber) entry).reDoubleValue();
        im[i][j] = ((INumber) entry).imDoubleValue();
      }
    }
    return new RealMatrix[] {new Array2DRowRealMatrix(re, false),
        new Array2DRowRealMatrix(im, false)};
  }

  /** The guard digits of the Newton steps in arbitrary precision. */
  private static final long GUARD_DIGITS = 10L;

  /**
   * The solution in <code>precision</code> digits by Newton steps from the machine solution, see
   * {@link DiscreteRiccatiRefinement}. The result has the digits which the steps reached.
   *
   * @return {@link F#NIL} if the steps don't reach more than machine precision
   */
  private static @AllowNIL IExpr refine(RealMatrix[] machineSolution, IAST[] matrices,
      long precision, boolean hermitian, boolean complex, EvalEngine engine) {
    final int n = matrices[0].argSize();
    final int m = matrices[3].argSize();
    final long working = precision + GUARD_DIGITS;
    final Apcomplex[][][] values = new Apcomplex[5][][];
    for (int i = 0; i < matrices.length; i++) {
      values[i] = toApcomplex(matrices[i], working, engine);
      if (values[i] == null) {
        return F.NIL;
      }
    }
    if (matrices.length == 4) {
      values[4] = new Apcomplex[n][m];
      for (Apcomplex[] row : values[4]) {
        java.util.Arrays.fill(row, Apcomplex.ZERO);
      }
    }
    final Apcomplex[][] seed = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        Apfloat re = new Apfloat(machineSolution[0].getEntry(i, j), working);
        seed[i][j] = complex
            ? new Apcomplex(re, new Apfloat(machineSolution[1].getEntry(i, j), working))
            : re;
      }
    }
    DiscreteRiccatiRefinement.Result result = DiscreteRiccatiRefinement.refine(values[0],
        values[1], values[2], values[3], values[4], seed, precision, GUARD_DIGITS, hermitian);
    if (result == null || result.digits <= ParserConfig.MACHINE_PRECISION) {
      return F.NIL;
    }
    final long digits = result.digits;
    return F.matrix((i, j) -> {
      Apcomplex value = result.x[i][j];
      if (value.equals(Apcomplex.ZERO)) {
        return F.C0;
      }
      if (complex) {
        return F.complexNum(value.precision(digits));
      }
      return value.real().signum() == 0 ? F.C0 : F.num(value.real().precision(digits));
    }, n, n);
  }

  /**
   * The entries of a numeric matrix with <code>digits</code> digits.
   *
   * @return <code>null</code> if an entry isn't a number
   */
  private static Apcomplex[][] toApcomplex(IAST matrix, long digits, EvalEngine engine) {
    final int rows = matrix.argSize();
    final int columns = matrix.arg1().argSize();
    final Apcomplex[][] result = new Apcomplex[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        IExpr entry = matrix.getPart(i + 1, j + 1);
        if (!(entry instanceof INum) && !(entry instanceof IComplexNum)) {
          if (entry.isZero()) {
            result[i][j] = Apcomplex.ZERO;
            continue;
          }
          entry = engine.evalN(entry, digits);
        }
        if (entry.isZero()) {
          result[i][j] = Apcomplex.ZERO;
        } else if (entry instanceof INum) {
          result[i][j] = ((INum) entry).apfloatValue().precision(digits);
        } else if (entry instanceof IComplexNum) {
          result[i][j] = ((IComplexNum) entry).apcomplexValue().precision(digits);
        } else {
          return null;
        }
      }
    }
    return result;
  }

  /**
   * The exact solution of a system with a single state and a single input: the stabilizing root of
   * <code>b<sup>2</sup> x<sup>2</sup> + ((1 - a<sup>2</sup>) r - q b<sup>2</sup> + 2 a b p) x + p<sup>2</sup> - q r == 0</code>.
   *
   * @return {@link F#NIL} for a larger or a complex system
   */
  private static @AllowNIL IExpr exactSolution(IAST[] matrices, EvalEngine engine) {
    if (matrices[0].argSize() != 1 || matrices[3].argSize() != 1) {
      return F.NIL;
    }
    final IExpr[] s = new IExpr[5];
    for (int i = 0; i < matrices.length; i++) {
      s[i] = matrices[i].getPart(1, 1);
      if (!s[i].isRealResult()) {
        return F.NIL;
      }
    }
    final IExpr a = s[0];
    final IExpr b = s[1];
    final IExpr q = s[2];
    final IExpr r = s[3];
    final IExpr p = matrices.length == 5 ? s[4] : F.C0;
    if (b.isZero()) {
      // the closed loop is a
      if (r.isZero() || isZero(F.Subtract(F.Abs(a), F.C1), engine)) {
        return Errors.printMessage(S.DiscreteRiccatiSolve, "ncsol", F.CEmptyList, engine);
      }
      if (Math.abs(engine.evalDouble(a)) > 1.0) {
        return Errors.printMessage(S.DiscreteRiccatiSolve, "nosol", F.CEmptyList, engine);
      }
      return F.list(F.list(engine.evaluate(F.Together(
          F.Divide(F.Subtract(q, F.Divide(F.Sqr(p), r)), F.Subtract(F.C1, F.Sqr(a)))))));
    }
    IExpr c2 = F.Sqr(b);
    IExpr c1 = F.Plus(F.Times(F.Subtract(F.C1, F.Sqr(a)), r), F.Times(F.CN1, q, F.Sqr(b)),
        F.Times(F.C2, a, b, p));
    IExpr c0 = F.Subtract(F.Sqr(p), F.Times(q, r));
    IExpr discriminant = engine.evaluate(F.Subtract(F.Sqr(c1), F.Times(F.C4, c2, c0)));
    if (engine.evalDouble(discriminant) <= 0.0) {
      // complex roots or a double root: the closed loop is on the unit circle
      return Errors.printMessage(S.DiscreteRiccatiSolve, "ncsol", F.CEmptyList, engine);
    }
    IExpr[] roots = {
        F.Divide(F.Plus(F.Negate(c1), F.Sqrt(discriminant)), F.Times(F.C2, c2)),
        F.Divide(F.Subtract(F.Negate(c1), F.Sqrt(discriminant)), F.Times(F.C2, c2))};
    boolean onUnitCircle = false;
    for (IExpr root : roots) {
      IExpr x = engine.evaluate(root);
      IExpr simplified = TimeLimits.evaluateOrNil(F.Simplify(x), SIMPLIFY_MILLIS);
      if (simplified.isPresent()) {
        x = simplified;
      }
      if (isZero(F.Plus(r, F.Times(F.Sqr(b), x)), engine)) {
        onUnitCircle = true;
        continue;
      }
      double closedLoop = Math.abs(engine.evalDouble(F.Subtract(a,
          F.Times(b, F.Plus(F.Times(b, x, a), p), F.Power(F.Plus(r, F.Times(F.Sqr(b), x)), F.CN1)))));
      if (closedLoop < 1.0 - 1.0e-12) {
        return F.list(F.list(x));
      }
      onUnitCircle |= closedLoop <= 1.0 + 1.0e-12;
    }
    return Errors.printMessage(S.DiscreteRiccatiSolve, onUnitCircle ? "ncsol" : "nosol",
        F.CEmptyList, engine);
  }

  /** The time for simplifying the exact solution. */
  private static final long SIMPLIFY_MILLIS = 2000L;

  /** Whether the exact numeric value <code>expr</code> is zero. */
  private static boolean isZero(IExpr expr, EvalEngine engine) {
    return engine.evaluate(F.PossibleZeroQ(expr)).isTrue();
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }

  /** The third argument only exists to tell an argument which is no option from an option. */
  @Override
  public int ruleOptionPosition() {
    return 3;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, S.Method, S.Automatic);
    // the General nosol message has another text
    newSymbol.putMessage(IPatternMatcher.SET, "nosol",
        F.stringx(Errors.DISCRETE_RICCATI_NOSOL));
  }
}
