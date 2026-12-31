package org.matheclipse.core.reflection.system;

import java.util.function.Predicate;
import org.apfloat.Apcomplex;
import org.hipparchus.complex.Complex;
import org.hipparchus.linear.Array2DRowRealMatrix;
import org.hipparchus.linear.MatrixUtils;
import org.hipparchus.linear.RealMatrix;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.ASTRealMatrix;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.ITensorAccess;
import org.matheclipse.external.apfloat.ApfloatMatrixMath;

public class MatrixExp extends AbstractFunctionEvaluator {

  /**
   * Test if the given matrix contains a row of zeroes. {@link S#Eigensystem} pads the eigenvector
   * list of a defective matrix with zero vectors, so this is the exact signature of a matrix which
   * cannot be diagonalized.
   *
   * @param matrix a list of rows
   * @return <code>true</code> if at least one non-empty row consists only of zeroes
   */
  private static boolean hasZeroRow(IAST matrix) {
    for (int i = 1; i < matrix.size(); i++) {
      IExpr row = matrix.get(i);
      if (row.isList()) {
        IAST rowAST = (IAST) row;
        if (rowAST.argSize() > 0 && rowAST.forAll(x -> x.isZero())) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Evaluate <code>expr</code> without letting its messages reach the user.
   *
   * @param expr the expression to evaluate
   * @param engine the evaluation engine
   * @return the evaluated expression
   */
  private static IExpr evalQuiet(IExpr expr, EvalEngine engine) {
    final boolean quietMode = engine.isQuietMode();
    try {
      engine.setQuietMode(true);
      return engine.evaluate(expr);
    } finally {
      engine.setQuietMode(quietMode);
    }
  }

  /**
   * The value of the function for an entry of a diagonal matrix. The numeric mode, which is switched
   * on by an inexact number in another entry, doesn't change the constants of a symbolic one.
   */
  private static IExpr scalarValue(IExpr entry,
      java.util.function.Function<IExpr, IExpr> scalarFn, EvalEngine engine) {
    final boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(numericMode && entry.isNumericFunction(true));
      return engine.evaluate(scalarFn.apply(entry));
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  /** Whether all entries outside of the diagonal are exactly zero. */
  private static boolean isDiagonal(IExpr matrix, int n) {
    if (!matrix.isList() || matrix.argSize() != n) {
      return false;
    }
    for (int i = 1; i <= n; i++) {
      IExpr row = ((IAST) matrix).get(i);
      if (!row.isList() || row.argSize() != n) {
        return false;
      }
      for (int j = 1; j <= n; j++) {
        if (i != j && !F.isExactZero(((IAST) row).get(j))) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * Applies a scalar function f to each eigenvalue and reconstructs the matrix via diagonalization:
   * result = P * diag(f(λ₁),...,f(λₙ)) * P⁻¹
   */
  protected static IExpr applyScalarFunctionViaEigensystem(IExpr matX, int n,
      java.util.function.Function<IExpr, IExpr> scalarFn, EvalEngine engine) {

    if (isDiagonal(matX, n)) {
      final boolean inexact = !matX.isFree(x -> x.isInexactNumber(), false);
      final IExpr zero = inexact ? F.CD0 : F.C0;
      IASTAppendable diagonal = F.ListAlloc(n);
      for (int i = 1; i <= n; i++) {
        final int row = i;
        final IExpr entry = ((IAST) ((IAST) matX).get(i)).get(i);
        final IExpr value = scalarValue(entry, scalarFn, engine);
        diagonal.append(F.mapRange(1, n + 1, j -> j == row ? value : zero));
      }
      return Convert.simplifyMatrixEntries(diagonal, engine);
    }
    IExpr eigenSys = engine.evaluate(F.Eigensystem(matX));
    if (eigenSys.isList2()) {
      IAST eigenValues = (IAST) eigenSys.first();
      IAST eigenVectors = (IAST) eigenSys.second();

      if (hasZeroRow(eigenVectors)) {
        // `Eigensystem` pads a defective (non-diagonalizable) matrix with zero eigenvectors, so the
        // transformation matrix is singular and diagonalization cannot work. Leaving now skips a
        // doomed `Inverse`, whose `Inverse::sing` and `RowReduce` messages would otherwise reach
        // the user before the caller falls back to the `JordanDecomposition` path.
        return F.NIL;
      }

      // Eigensystem returns eigenvectors as rows; P needs them as columns
      IExpr P = engine.evaluate(F.Transpose(eigenVectors));
      // A `P` that is singular for some other reason has to stay silent as well: every caller has a
      // fallback, so a failure here is not something the user did wrong.
      IExpr Pinv = evalQuiet(F.Inverse(P), engine);

      if (MatrixFunction.isNearlySingular(Pinv)) {
        // the caller takes MatrixFunction, which has a method for such a matrix
        return F.NIL;
      }
      if (Pinv.isMatrix() != null && !Pinv.has(S.Indeterminate) && !Pinv.isDirectedInfinity()) {
        IASTAppendable fD = F.ListAlloc(n);
        for (int i = 1; i <= n; i++) {
          IASTAppendable row = F.ListAlloc(n);
          IExpr expLogFunction = scalarFn.apply(eigenValues.get(i));
          for (int j = 1; j <= n; j++) {
            row.append(i == j ? expLogFunction : F.C0);
          }
          fD.append(row);
        }
        IExpr result = LinearAlgebraUtil.dotTogether(engine, P,
            LinearAlgebraUtil.dotTogether(engine, fD, Pinv));
        if (result.isList()) {
          // the product is built with the raw field operations, so normalize the entries
          return Convert.simplifyMatrixEntries(result, engine);
        }
      }
    }
    return F.NIL;
  }

  private IExpr computeMatrix2x2(IExpr a, IExpr b, IExpr c, IExpr d, EvalEngine engine) {
    if (b.isPossibleZero(true)) {
      if (a.isPossibleZero(true) && d.isPossibleZero(true)) {
        // b=0, a=0, d=0 → e^A = {{1,0},{c,1}}
        return F.List(F.List(F.C1, F.C0), F.List(c, F.C1));
      }
      // b=0, a==d → limit of c*(e^a-e^d)/(a-d) = c*e^a
      if (engine.evaluate(F.Subtract(a, d)).isPossibleZero(true)) {
        IExpr expA = engine.evaluate(F.Exp(a));
        return F.list(F.list(expA, F.C0), F.list(engine.evaluate(F.Times(c, expA)), expA));
      }
      // {{E^a,0},{(c*(E^a-E^d))/(a-d),E^d}}
      IExpr v2 = F.Exp(a);
      IExpr v1 = F.Exp(d);
      return F.list(F.list(v2, F.C0),
          F.list(F.Times(c, F.Power(F.Subtract(a, d), F.CN1), F.Subtract(v2, v1)), v1));
    }
    if (c.isPossibleZero(true)) {
      if (a.isPossibleZero(true) && d.isPossibleZero(true)) {
        // c=0, a=0, d=0 → e^A = {{1,b},{0,1}}
        return F.List(F.List(F.C1, b), F.List(F.C0, F.C1));
      }
      // c=0, a==d → limit of b*(e^a-e^d)/(a-d) = b*e^a
      if (engine.evaluate(F.Subtract(a, d)).isPossibleZero(true)) {
        IExpr expA = engine.evaluate(F.Exp(a));
        return F.list(F.list(expA, engine.evaluate(F.Times(b, expA))), F.list(F.C0, expA));
      }
      // {{E^a,(b*(E^a-E^d))/(a-d)},{0,E^d}}
      IExpr v2 = F.Exp(a);
      IExpr v1 = F.Exp(d);
      return F.list(F.list(v2, F.Times(b, F.Power(F.Subtract(a, d), F.CN1), F.Subtract(v2, v1))),
          F.list(F.C0, v1));
    }
    // Matches scaled rotation matrices of the form {{a, b}, {-b, a}}
    if (engine.evaluate(F.Subtract(a, d)).isPossibleZero(true) && b.plus(c).isPossibleZero(true)) {
      IExpr expA = engine.evaluate(F.Exp(a));
      IExpr cosB = engine.evaluate(F.Cos(b));
      IExpr sinB = engine.evaluate(F.Sin(b));

      IExpr e11 = engine.evaluate(F.Times(expA, cosB));
      IExpr e12 = engine.evaluate(F.Times(expA, sinB));
      IExpr e21 = engine.evaluate(F.Times(F.CN1, expA, sinB));

      return F.list(F.list(e11, e12), F.list(e21, e11));
    }
    if (a.isPossibleZero(true) && d.isPossibleZero(true)) {
      IExpr zeroDiagonalNegativeProduct = computeZeroDiagonalNegativeProduct(b, c, engine);
      if (zeroDiagonalNegativeProduct.isPresent()) {
        return zeroDiagonalNegativeProduct;
      }
      // {{1/(2*E^(Sqrt(b)*Sqrt(c)))+E^(Sqrt(b)*Sqrt(c))/2,-Sqrt(b)/(E^(Sqrt(b)*Sqrt(c))*
      // 2*Sqrt(c))+(Sqrt(b)*E^(Sqrt(b)*Sqrt(c)))/(2*Sqrt(c))},{-Sqrt(c)/(E^(Sqrt(b)*Sqrt(c))*
      // 2*Sqrt(b))+(Sqrt(c)*E^(Sqrt(b)*Sqrt(c)))/(2*Sqrt(b)),1/(2*E^(Sqrt(b)*Sqrt(c)))+E^(Sqrt(b)*Sqrt(c))/
      // 2}}
      IExpr v6 = F.Sqrt(b);
      IExpr v5 = F.Sqrt(c);
      IExpr v4 = F.Times(F.C2, v6);
      IExpr v3 = F.Times(F.C2, v5);
      IExpr v2 = F.Exp(F.Times(v6, v5));
      IExpr v1 = F.Plus(F.Times(F.C1D2, F.Power(v2, F.CN1)), F.Times(F.C1D2, v2));
      return F.list(
          F.list(v1,
              F.Plus(F.Times(F.CN1, v6, F.Power(F.Times(v2, v3), F.CN1)),
                  F.Times(v6, F.Power(v3, F.CN1), v2))),
          F.list(F.Plus(F.Times(F.CN1, F.Power(F.Times(v2, v4), F.CN1), v5),
              F.Times(F.Power(v4, F.CN1), v5, v2)), v1));
    }
    IExpr tr = engine.evaluate(F.Plus(a, d));
    IExpr det = engine.evaluate(F.Subtract(F.Times(a, d), F.Times(b, c)));

    // Discriminant: delta = tr^2 - 4*det
    IExpr delta = engine.evaluate(F.Subtract(F.Sqr(tr), F.Times(F.C4, det)));
    if (delta.isPossibleZero(true)) {
      // Defective / Repeated eigenvalue case: e^A = e^(tr/2) * (I + A - (tr/2)*I)
      IExpr trHalf = engine.evaluate(F.Divide(tr, F.C2));
      IExpr expTrHalf = engine.evaluate(F.Exp(trHalf));
      IExpr termI = engine.evaluate(F.Subtract(F.C1, trHalf));

      IASTAppendable row1 = F.ListAlloc(2);
      row1.append(engine.evaluate(F.Times(expTrHalf, F.Plus(termI, a))));
      row1.append(engine.evaluate(F.Times(expTrHalf, b)));

      IASTAppendable row2 = F.ListAlloc(2);
      row2.append(engine.evaluate(F.Times(expTrHalf, c)));
      row2.append(engine.evaluate(F.Times(expTrHalf, F.Plus(termI, d))));

      return F.list(row1, row2);
    } else {
      // Distinct eigenvalues case: e^A = (e^L1 - e^L2)/(L1 - L2) * A + (L1*e^L2 - L2*e^L1)/(L1
      // - L2) * I
      IExpr sqrtDelta = engine.evaluate(F.Power(delta, F.C1D2));
      IExpr lambda1 = engine.evaluate(F.Divide(F.Plus(tr, sqrtDelta), F.C2));
      IExpr lambda2 = engine.evaluate(F.Divide(F.Subtract(tr, sqrtDelta), F.C2));

      IExpr diffL = engine.evaluate(F.Subtract(lambda1, lambda2));
      if (!diffL.isPossibleZero(true)) {
        // {{(-(a-d-Sqrt(a^2+4*b*c-2*a*d+d^2))*E^(a/2+d/2-Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/(2*Sqrt(a^
        // 2+4*b*c-2*a*d+d^2))+((a-d+Sqrt(a^2+4*b*c-2*a*d+d^2))*E^(a/2+d/2+Sqrt(a^2+4*b*c-2*a*d+d^
        // 2)/2))/(2*Sqrt(a^2+4*b*c-2*a*d+d^2)),(-b*E^(a/2+d/2-Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/Sqrt(a^
        // 2+4*b*c-2*a*d+d^2)+(b*E^(a/2+d/2+Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/Sqrt(a^2+4*b*c-2*a*d+d^
        // 2)},{(-c*E^(a/2+d/2-Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/Sqrt(a^2+4*b*c-2*a*d+d^2)+(c*E^(a/
        // 2+d/2+Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/Sqrt(a^2+4*b*c-2*a*d+d^2),(-(-a+d-Sqrt(a^2+4*b*c-
        // 2*a*d+d^2))*E^(a/2+d/2-Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/(2*Sqrt(a^2+4*b*c-2*a*d+d^2))+((-a+d+Sqrt(a^
        // 2+4*b*c-2*a*d+d^2))*E^(a/2+d/2+Sqrt(a^2+4*b*c-2*a*d+d^2)/2))/(2*Sqrt(a^2+4*b*c-2*a*d+d^
        // 2))}}
        IExpr v8 = F.Negate(a);
        IExpr v7 = F.Negate(d);
        IExpr v6 =
            F.Power(F.Plus(F.Sqr(a), F.Times(F.C4, b, c), F.Times(F.CN2, a, d), F.Sqr(d)), F.CN1D2);
        IExpr v5 = F.Sqrt(F.Plus(F.Sqr(a), F.Times(F.C4, b, c), F.Times(F.CN2, a, d), F.Sqr(d)));
        IExpr v4 = F.Negate(v5);
        IExpr v3 = F.Power(F.Times(F.C2, v5), F.CN1);
        IExpr v2 = F.Exp(F.Plus(F.Times(F.C1D2, a), F.Times(F.C1D2, d), F.Times(F.CN1D2, v5)));
        IExpr v1 = F.Exp(F.Plus(F.Times(F.C1D2, a), F.Times(F.C1D2, d), F.Times(F.C1D2, v5)));
        return F.list(
            F.list(
                F.Plus(F.Times(F.CN1, v3, F.Plus(a, v7, v4), v2),
                    F.Times(v3, F.Plus(a, v7, v5), v1)),
                F.Plus(F.Times(F.CN1, b, v6, v2), F.Times(b, v6, v1))),
            F.list(F.Plus(F.Times(F.CN1, c, v6, v2), F.Times(c, v6, v1)), F.Plus(
                F.Times(F.CN1, v3, F.Plus(v8, d, v4), v2), F.Times(v3, F.Plus(v8, d, v5), v1))));

      }
      return F.NIL;
    }
  }

  /**
   * The exponential of <code>u*B</code> for a matrix <code>B</code> of numbers and one symbolic
   * factor <code>u</code> of all entries, by the eigenvalues of <code>B</code>. The eigenvalues of
   * the product itself would have the root <code>Sqrt(u^2)</code>.
   *
   * @return {@link F#NIL} if the matrix isn't such a product or its exponential isn't found
   */
  private static @AllowNIL IExpr commonFactorExp(IExpr matrix, int n, EvalEngine engine) {
    if (!matrix.isList()) {
      return F.NIL;
    }
    IExpr factor = F.NIL;
    final IASTAppendable numbers = F.ListAlloc(n);
    for (IExpr row : (IAST) matrix) {
      final IASTAppendable numberRow = F.ListAlloc(n);
      for (IExpr entry : (IAST) row) {
        if (entry.isZero()) {
          numberRow.append(F.C0);
          continue;
        }
        IExpr number = F.C1;
        IExpr symbolic = entry;
        if (entry.isTimes()) {
          final IAST product = (IAST) entry;
          number = product.select(x -> x.isNumericFunction(true)).oneIdentity1();
          symbolic = product.select(x -> !x.isNumericFunction(true)).oneIdentity1();
        }
        if (symbolic.isNumericFunction(true) || symbolic.isPlus()
            || (factor.isPresent() && !factor.equals(symbolic))) {
          return F.NIL;
        }
        factor = symbolic;
        numberRow.append(number);
      }
      numbers.append(numberRow);
    }
    if (factor.isNIL()) {
      return F.NIL;
    }
    final IExpr u = factor;
    if (n == 2) {
      return commonFactorExp2x2(numbers, u, engine);
    }
    final IExpr result = applyScalarFunctionViaEigensystem(numbers, n,
        lambda -> engine.evaluate(F.Exp(F.Times(lambda, u))), engine);
    if (result.isPresent()) {
      return result;
    }
    // a defective matrix: MatrixFunction uses its Jordan form
    final IExpr function = engine.evaluate(F.MatrixFunction(F.Function(F.Exp(F.Times(F.Slot1, u))), numbers));
    return function.isAST(S.MatrixFunction) ? F.NIL : function;
  }

  /**
   * The exponential of <code>u*B</code> for a 2x2 matrix <code>B</code> of numbers. With
   * <code>h=Tr(B)/2</code>, <code>N=B-h*I</code> and <code>w^2=h^2-Det(B)</code> it is
   * <code>E^(h*u)*(Cosh(w*u)*I+Sinh(w*u)/w*N)</code>.
   */
  private static @AllowNIL IExpr commonFactorExp2x2(IAST numbers, IExpr u, EvalEngine engine) {
    final IExpr a = numbers.getPart(1, 1);
    final IExpr b = numbers.getPart(1, 2);
    final IExpr c = numbers.getPart(2, 1);
    final IExpr d = numbers.getPart(2, 2);
    final IExpr half = engine.evaluate(F.Times(F.C1D2, F.Plus(a, d)));
    // ((a-d)/2)^2+b*c
    final IExpr square = engine.evaluate(
        F.Plus(F.Sqr(F.Times(F.C1D2, F.Subtract(a, d))), F.Times(b, c)));
    final IExpr even;
    final IExpr odd;
    if (square.isPossibleZero(true)) {
      even = F.Exp(F.Times(half, u));
      odd = F.Times(even, u);
    } else if (square.isNegativeResult()) {
      final IExpr w = engine.evaluate(F.Sqrt(F.Negate(square)));
      final IExpr exp = F.Exp(F.Times(half, u));
      even = F.Times(exp, F.Cos(F.Times(w, u)));
      odd = F.Times(exp, F.Power(w, F.CN1), F.Sin(F.Times(w, u)));
    } else {
      final IExpr w = engine.evaluate(F.Sqrt(square));
      final IExpr exp1 = F.Exp(F.Times(engine.evaluate(F.Expand(F.Plus(half, w))), u));
      final IExpr exp2 = F.Exp(F.Times(engine.evaluate(F.Expand(F.Subtract(half, w))), u));
      even = F.Times(F.C1D2, F.Plus(exp1, exp2));
      odd = F.Times(F.C1D2, F.Power(w, F.CN1), F.Subtract(exp1, exp2));
    }
    return engine.evaluate(F.list( //
        F.list(F.Plus(even, F.Times(F.Subtract(a, half), odd)), F.Times(b, odd)), //
        F.list(F.Times(c, odd), F.Plus(even, F.Times(F.Subtract(d, half), odd)))));
  }

  /**
   * The exponential of a matrix of numbers with at least one inexact number by scaling and squaring.
   * The eigenvector route loses digits where the eigenvalues are complex or close together, and has
   * no eigenvectors for a defective matrix.
   *
   * @return {@link F#NIL} if an entry isn't a number
   */
  private static @AllowNIL IExpr numericExponential(IAST rows, int n, EvalEngine engine) {
    long precision = Long.MAX_VALUE;
    boolean machine = false;
    boolean real = true;
    Complex[][] values = new Complex[n][n];
    double norm = 0.0;
    for (int i = 0; i < n; i++) {
      IAST row = (IAST) rows.get(i + 1);
      double rowSum = 0.0;
      for (int j = 0; j < n; j++) {
        IExpr entry = row.get(j + 1);
        if (!entry.isNumber() && !entry.isNumericFunction(true)) {
          return F.NIL;
        }
        if (entry.isInexactNumber()) {
          machine |= entry.isMachineNumber();
          // a zero has no digits: only its accuracy is known
          precision = Math.min(precision,
              entry instanceof ApfloatNum && entry.isZero()
                  ? (long) Math.max(1.0, Math.min(Integer.MAX_VALUE,
                      ((ApfloatNum) entry).significanceAccuracy()))
                  : ((INumber) entry).apcomplexValue().precision());
        }
        real &= entry.isReal() || entry.isRealResult();
        values[i][j] = entry.evalfc();
        rowSum += values[i][j].norm();
      }
      norm = Math.max(norm, rowSum);
    }
    if (!Double.isFinite(norm)) {
      return F.NIL;
    }
    if (!machine) {
      if (norm > 1.0e6 || precision >= Integer.MAX_VALUE) {
        return F.NIL;
      }
      // an entry may be smaller than the largest one by a factor of E^(2 norm)
      final long digits = precision + 3 + (long) Math.min(1000.0, 0.87 * norm);
      Apcomplex[][] a = new Apcomplex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          IExpr entry = engine.evalN(((IAST) rows.get(i + 1)).get(j + 1), digits);
          if (!entry.isNumber()) {
            return F.NIL;
          }
          a[i][j] = ((INumber) entry).apcomplexValue();
        }
      }
      final Apcomplex[][] result =
          ApfloatMatrixMath.exponential(a, norm, digits, () -> engine.checkTimeLimit());
      final boolean[][] zero = structuralZeros(rows, n);
      final long p = precision;
      return F.matrix((i, j) -> zero[i][j] ? F.C0
          : result[i][j].imag().signum() == 0 ? F.num(result[i][j].real().precision(p))
              : F.complexNum(result[i][j].precision(p)),
          n, n);
    }
    try {
      if (real) {
        double[][] re = new double[n][n];
        for (int i = 0; i < n; i++) {
          for (int j = 0; j < n; j++) {
            re[i][j] = values[i][j].getReal();
          }
        }
        final RealMatrix exponential =
            MatrixUtils.matrixExponential(new Array2DRowRealMatrix(re, false));
        if (n > 2) {
          return new ASTRealMatrix(exponential, false);
        }
        // the closed form has the numbers beyond the range of a double
        return !isFinite(exponential) ? F.NIL
            : F.matrix((i, j) -> F.num(exponential.getEntry(i, j)), n, n);
      }
      // the exponential of {{Re(a), -Im(a)}, {Im(a), Re(a)}} has the same form
      double[][] blocks = new double[2 * n][2 * n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          blocks[i][j] = blocks[n + i][n + j] = values[i][j].getReal();
          blocks[n + i][j] = values[i][j].getImaginary();
          blocks[i][n + j] = -values[i][j].getImaginary();
        }
      }
      final RealMatrix exponential =
          MatrixUtils.matrixExponential(new Array2DRowRealMatrix(blocks, false));
      return n == 2 && !isFinite(exponential) ? F.NIL : F.matrix(
          (i, j) -> F.complexNum(exponential.getEntry(i, j), exponential.getEntry(n + i, j)), n, n);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  private static boolean isFinite(RealMatrix matrix) {
    return Double.isFinite(matrix.getNorm1());
  }

  /**
   * The entries which are zero in every power of the matrix, because of the places of the exact
   * zeros in it.
   */
  private static boolean[][] structuralZeros(IAST rows, int n) {
    boolean[][] reachable = new boolean[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        reachable[i][j] = i == j || !F.isExactZero(((IAST) rows.get(i + 1)).get(j + 1));
      }
    }
    for (int k = 0; k < n; k++) {
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          reachable[i][j] |= reachable[i][k] && reachable[k][j];
        }
      }
    }
    boolean[][] zero = new boolean[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        zero[i][j] = !reachable[i][j];
      }
    }
    return zero;
  }

  private IExpr computeMatrixExp(ITensorAccess matrix, int n, EvalEngine engine) {
    if (n == 1) {
      IExpr a = matrix.getIndex(1, 1);
      return F.List(F.List(F.Exp(a)));
    }
    IExpr normal = matrix.normal(false);
    IAST rows = normal.isAST() ? (IAST) normal : F.CEmptyList;
    if (!rows.isFree(x -> x.isInexactNumber(), false)) {
      IExpr numeric = numericExponential(rows, n, engine);
      if (numeric.isPresent()) {
        return numeric;
      }
    }
    final IExpr product = commonFactorExp(normal, n, engine);
    if (product.isPresent()) {
      return product;
    }
    if (n == 2) {
      IExpr a = matrix.getIndex(1, 1);
      IExpr b = matrix.getIndex(1, 2);
      IExpr c = matrix.getIndex(2, 1);
      IExpr d = matrix.getIndex(2, 2);
      return computeMatrix2x2(a, b, c, d, engine);
    }
    if (!engine.isNumericMode() && !matrix.isNumericArgument()) {
      return applyScalarFunctionViaEigensystem(matrix.normal(false), n,
          lambda -> engine.evaluate(F.Exp(lambda)), engine);
    }
    // Numeric/fallback diagonalization path — now delegates to shared helper
    boolean oldNumericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(true);
      return applyScalarFunctionViaEigensystem(matrix.normal(false), n,
          lambda -> engine.evaluate(F.Exp(lambda)), engine);
    } finally {
      engine.setNumericMode(oldNumericMode);
    }
  }

  private IExpr computeZeroDiagonalNegativeProduct(IExpr b, IExpr c, EvalEngine engine) {
    IExpr bc = engine.evaluate(F.Times(b, c));
    if (bc.isNegativeResult()) {
      IExpr omega = engine.evaluate(F.Sqrt(F.Negate(bc)));
      IExpr cosOmega = engine.evaluate(F.Cos(omega));
      IExpr sinOmegaOverOmega = engine.evaluate(F.Divide(F.Sin(omega), omega));
      return F.list(F.List(cosOmega, engine.evaluate(F.Times(b, sinOmegaOverOmega))), //
          F.List(engine.evaluate(F.Times(c, sinOmegaOverOmega)), cosOmega));
    }
    return F.NIL;
  }

  /** Test if <code>expr</code> is the rule <code>Parameter-&gt;value</code>. */
  private static boolean isParameterOption(IExpr expr) {
    return expr.isRuleAST() && (expr.first() == S.Parameter || expr.first().isString("Parameter"));
  }

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr parameter = F.C1;
    IAST call = ast;
    while (call.argSize() > 1 && call.last().isRuleAST()) {
      IExpr option = call.last();
      if (isParameterOption(option)) {
        parameter = option.second();
      } else if (option.first() != S.Method) {
        return F.NIL;
      }
      call = call.most();
    }
    if (call.argSize() > 2) {
      return F.NIL;
    }
    if (!parameter.isOne()) {
      // the exponential of the matrix multiplied by the parameter
      IExpr scaled = F.Times(call.arg1(), parameter);
      return call.isAST1() ? F.MatrixExp(scaled) : F.binaryAST2(S.MatrixExp, scaled, call.arg2());
    }
    return matrixExp(call, engine);
  }

  /**
   * The exponential of a matrix with machine numbers has no exact numbers as entries. An entry with
   * a symbol, like <code>E^b</code>, stays as it is.
   */
  private static IExpr numericEntries(IExpr matrix, IExpr exponential, EvalEngine engine) {
    if (exponential.isMatrix(false) == null || !exponential.isList()
        || matrix.isFree(x -> x.isInexactNumber(), false)
        || !matrix.isFree(x -> x.isInexactNumber() && !x.isMachineNumber(), false)) {
      return exponential;
    }
    final IAST rows = (IAST) exponential;
    final Predicate<IExpr> isExact = x -> x.isNumericFunction() && !x.isInexactNumber();
    if (rows.forAll(row -> !row.isList() || !((IAST) row).exists(isExact))) {
      return exponential;
    }
    final IAST result = rows.map(row -> row.isList()
        ? ((IAST) row).map(x -> isExact.test(x) ? engine.evalN(x) : x)
        : row);
    if (rows.hasFlag(Flag.IS_MATRIX)) {
      // keep the output with one row in each line
      result.isMatrix(true);
    }
    return result;
  }

  private IExpr matrixExp(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    int[] dim = arg1.isMatrix();
    if (dim != null && dim[0] == dim[1]) {
      int n = dim[0];
      IExpr v = ast.argSize() == 2 ? ast.arg2() : null;

      IExpr expMat = computeMatrixExp((ITensorAccess) arg1, n, engine);
      if (expMat.isPresent()) {
        // The 1x1 and 2x2 closed forms are assembled term by term and return without passing
        // through the eigensystem path's normalization, so apply it here. It has to happen before
        // the optional `Dot`, so that the vector product is built from normalized entries.
        expMat = numericEntries(arg1, Convert.simplifyMatrixEntries(expMat, engine), engine);
        if (v != null) {
          return LinearAlgebraUtil.dotTogether(engine, expMat, v);
        }
        if (arg1.isSparseArray() && !expMat.isFree(IExpr::isInexactNumber, false)) {
          // the exponential of a machine number sparse array is a sparse array
          return engine.evaluate(F.SparseArray(expMat));
        }
        return expMat;
      }

      // Fallback to MatrixFunction for defective matrices (which uses JordanDecomposition
      // internally)
      IExpr fallback =
          numericEntries(arg1, engine.evaluate(F.MatrixFunction(S.Exp, arg1)), engine);
      if (fallback.isPresent() && !fallback.isAST(S.MatrixFunction)) {
        if (v != null) {
          return LinearAlgebraUtil.dotTogether(engine, fallback, v);
        }
        return fallback;
      }
    }
    return F.NIL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_1_4;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    setOptions(newSymbol, F.list(F.Rule(S.Method, S.Automatic), F.Rule(S.Parameter, F.C1)));
  }

}
