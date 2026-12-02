package org.matheclipse.core.eval;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Contiguous relations of the Gauss hypergeometric function in matrix form.
 *
 * <p>
 * With the vector <code>F(a) = {Hypergeometric2F1(alpha,beta,gamma,z),
 * Hypergeometric2F1(alpha+1,beta+1,gamma+1,z)}</code> for the parameters
 * <code>a = (alpha,beta;gamma)</code>, raising one parameter by one is a linear map
 * <code>F(a+e_i) == A_i(a) . F(a)</code> with a <code>2x2</code> matrix <code>A_i(a)</code> of
 * rational functions in <code>alpha, beta, gamma, z</code>. The products of these matrices along
 * any lattice path from <code>a</code> to <code>a+(p,q;r)</code> are equal, so
 *
 * <pre>
 * Hypergeometric2F1(alpha+p, beta+q, gamma+r, z) ==
 *   R * Hypergeometric2F1(alpha, beta, gamma, z) + Q * Hypergeometric2F1(alpha+1, beta+1, gamma+1, z)
 * </pre>
 *
 * <p>
 * with rational functions <code>R, Q</code> which depend only on the integer shift
 * <code>(p,q;r)</code>.
 *
 * <p>
 * The matrices are those of K. Iwasaki, <i>On Some Hypergeometric Summations</i>, arXiv:1408.5658,
 * section 11.2, Table 5.
 */
public final class HypergeometricContiguity {

  /** The largest number of unit steps <code>|p|+|q|+|r|</code> of a shift. */
  public static final int MAX_STEPS = 64;

  private HypergeometricContiguity() {}

  /**
   * The matrix <code>A_1(a)</code> which raises <code>alpha</code> by one.
   *
   * @return <code>{{1, beta*z/gamma}, {-gamma/((alpha+1)*(z-1)),
   *         (gamma-alpha-1-beta*z)/((alpha+1)*(z-1))}}</code>
   */
  public static IAST matrixA1(IExpr alpha, IExpr beta, IExpr gamma, IExpr z) {
    return matrixA12(alpha, beta, gamma, z);
  }

  /**
   * The matrix <code>A_2(a)</code> which raises <code>beta</code> by one; it is
   * <code>A_1</code> with <code>alpha</code> and <code>beta</code> exchanged.
   *
   * @return <code>{{1, alpha*z/gamma}, {-gamma/((beta+1)*(z-1)),
   *         (gamma-beta-1-alpha*z)/((beta+1)*(z-1))}}</code>
   */
  public static IAST matrixA2(IExpr alpha, IExpr beta, IExpr gamma, IExpr z) {
    return matrixA12(beta, alpha, gamma, z);
  }

  /**
   * The matrix <code>A_3(a)</code> which raises <code>gamma</code> by one.
   *
   * @return <code>{{gamma*(gamma-alpha-beta)/D, -alpha*beta*(z-1)/D},
   *         {gamma*(gamma+1)/(D*z), gamma*(gamma+1)*(z-1)/(D*z)}}</code> with
   *         <code>D = (gamma-alpha)*(gamma-beta)</code>
   */
  public static IAST matrixA3(IExpr alpha, IExpr beta, IExpr gamma, IExpr z) {
    IExpr d = F.Times(F.Subtract(gamma, alpha), F.Subtract(gamma, beta));
    IExpr dz = F.Times(d, z);
    IExpr zm1 = F.Subtract(z, F.C1);
    IExpr gg1 = F.Times(gamma, F.Plus(gamma, F.C1));
    return F.List(
        F.List(F.Divide(F.Times(gamma, F.Subtract(F.Subtract(gamma, alpha), beta)), d),
            F.Negate(F.Divide(F.Times(alpha, beta, zm1), d))),
        F.List(F.Divide(gg1, dz), F.Divide(F.Times(gg1, zm1), dz)));
  }

  /** <code>A_1</code> raising <code>x</code>, the other numerator parameter is <code>y</code>. */
  private static IAST matrixA12(IExpr x, IExpr y, IExpr gamma, IExpr z) {
    IExpr d = F.Times(F.Plus(x, F.C1), F.Subtract(z, F.C1));
    return F.List(F.List(F.C1, F.Divide(F.Times(y, z), gamma)),
        F.List(F.Negate(F.Divide(gamma, d)),
            F.Divide(F.Subtract(F.Subtract(F.Subtract(gamma, x), F.C1), F.Times(y, z)), d)));
  }

  /**
   * The matrix <code>A(a;p)</code> with <code>F(a+p) == A(a;p) . F(a)</code> for the integer
   * shift <code>p = (p,q;r)</code>. A negative step uses the inverse of the matrix one step below.
   * The entries are brought over a common denominator after every step.
   *
   * @param alpha the first numerator parameter
   * @param beta the second numerator parameter
   * @param gamma the denominator parameter
   * @param z the argument
   * @param p the shift of <code>alpha</code>
   * @param q the shift of <code>beta</code>
   * @param r the shift of <code>gamma</code>
   * @param engine the evaluation engine
   * @return the <code>2x2</code> matrix or {@link F#NIL} if a step matrix is undefined or
   *         singular for these parameters (for example <code>z == 0</code>, <code>z == 1</code>
   *         or <code>gamma == alpha</code> on the path) or the shift has more than
   *         {@link #MAX_STEPS} unit steps
   */
  public static @AllowNIL IAST contiguityMatrix(IExpr alpha, IExpr beta, IExpr gamma, IExpr z,
      int p, int q, int r, EvalEngine engine) {
    if (Math.abs((long) p) + Math.abs((long) q) + Math.abs((long) r) > MAX_STEPS) {
      return F.NIL;
    }
    if (isZero(z, engine) || isZero(F.Subtract(z, F.C1), engine)) {
      return F.NIL;
    }
    IExpr[] m = {F.C1, F.C0, F.C0, F.C1};
    IExpr a = alpha;
    IExpr b = beta;
    IExpr c = gamma;
    // the path of the product in the paper: gamma first, then beta, then alpha
    for (int i = 0; i < Math.abs(r); i++) {
      engine.checkTimeLimit();
      if (r > 0) {
        if (isZero(F.Subtract(c, a), engine) || isZero(F.Subtract(c, b), engine)) {
          return F.NIL;
        }
        m = multiply(matrixA3(a, b, c, z), m, engine);
        c = engine.evaluate(F.Plus(c, F.C1));
      } else {
        IExpr c1 = engine.evaluate(F.Subtract(c, F.C1));
        // det A_3(a,b;c-1) == (c-1)*c*(z-1)/((c-1-a)*(c-1-b)*z)
        if (isZero(c1, engine) || isZero(c, engine) || isZero(F.Subtract(c1, a), engine)
            || isZero(F.Subtract(c1, b), engine)) {
          return F.NIL;
        }
        m = multiply(inverse(matrixA3(a, b, c1, z), engine), m, engine);
        c = c1;
      }
    }
    for (int i = 0; i < Math.abs(q); i++) {
      engine.checkTimeLimit();
      if (q > 0) {
        if (isZero(c, engine) || isZero(F.Plus(b, F.C1), engine)) {
          return F.NIL;
        }
        m = multiply(matrixA2(a, b, c, z), m, engine);
        b = engine.evaluate(F.Plus(b, F.C1));
      } else {
        IExpr b1 = engine.evaluate(F.Subtract(b, F.C1));
        // det A_2(a,b-1;c) == (c-b)/(b*(z-1))
        if (isZero(c, engine) || isZero(b, engine) || isZero(F.Subtract(c, b), engine)) {
          return F.NIL;
        }
        m = multiply(inverse(matrixA2(a, b1, c, z), engine), m, engine);
        b = b1;
      }
    }
    for (int i = 0; i < Math.abs(p); i++) {
      engine.checkTimeLimit();
      if (p > 0) {
        if (isZero(c, engine) || isZero(F.Plus(a, F.C1), engine)) {
          return F.NIL;
        }
        m = multiply(matrixA1(a, b, c, z), m, engine);
        a = engine.evaluate(F.Plus(a, F.C1));
      } else {
        IExpr a1 = engine.evaluate(F.Subtract(a, F.C1));
        // det A_1(a-1,b;c) == (c-a)/(a*(z-1))
        if (isZero(c, engine) || isZero(a, engine) || isZero(F.Subtract(c, a), engine)) {
          return F.NIL;
        }
        m = multiply(inverse(matrixA1(a1, b, c, z), engine), m, engine);
        a = a1;
      }
    }
    return F.List(F.List(m[0], m[1]), F.List(m[2], m[3]));
  }

  /**
   * The coefficients <code>{R, Q}</code> of
   * <code>Hypergeometric2F1(alpha+p, beta+q, gamma+r, z) == R * Hypergeometric2F1(alpha, beta,
   * gamma, z) + Q * Hypergeometric2F1(alpha+1, beta+1, gamma+1, z)</code>, the first row of
   * {@link #contiguityMatrix(IExpr, IExpr, IExpr, IExpr, int, int, int, EvalEngine)}.
   *
   * @return <code>{R, Q}</code> or {@link F#NIL} if the contiguity matrix is undefined
   */
  public static @AllowNIL IAST shiftCoefficients(IExpr alpha, IExpr beta, IExpr gamma, IExpr z,
      int p, int q, int r, EvalEngine engine) {
    IAST matrix = contiguityMatrix(alpha, beta, gamma, z, p, q, r, engine);
    if (matrix.isPresent()) {
      return (IAST) matrix.arg1();
    }
    return F.NIL;
  }

  /** <code>x . m</code> for the <code>2x2</code> list matrix <code>x</code>, row-major arrays. */
  private static IExpr[] multiply(IAST x, IExpr[] m, EvalEngine engine) {
    IExpr x11 = x.getPart(1, 1);
    IExpr x12 = x.getPart(1, 2);
    IExpr x21 = x.getPart(2, 1);
    IExpr x22 = x.getPart(2, 2);
    return new IExpr[] {together(F.Plus(F.Times(x11, m[0]), F.Times(x12, m[2])), engine),
        together(F.Plus(F.Times(x11, m[1]), F.Times(x12, m[3])), engine),
        together(F.Plus(F.Times(x21, m[0]), F.Times(x22, m[2])), engine),
        together(F.Plus(F.Times(x21, m[1]), F.Times(x22, m[3])), engine)};
  }

  /** The inverse of a regular <code>2x2</code> list matrix through its adjugate. */
  private static IAST inverse(IAST x, EvalEngine engine) {
    IExpr x11 = x.getPart(1, 1);
    IExpr x12 = x.getPart(1, 2);
    IExpr x21 = x.getPart(2, 1);
    IExpr x22 = x.getPart(2, 2);
    IExpr det = together(F.Subtract(F.Times(x11, x22), F.Times(x12, x21)), engine);
    return F.List(F.List(F.Divide(x22, det), F.Negate(F.Divide(x12, det))),
        F.List(F.Negate(F.Divide(x21, det)), F.Divide(x11, det)));
  }

  private static IExpr together(IExpr expr, EvalEngine engine) {
    return engine.evaluate(F.Together(expr));
  }

  /** <code>true</code> if <code>expr</code> expands to the exact zero. */
  private static boolean isZero(IExpr expr, EvalEngine engine) {
    return engine.evaluate(F.Expand(expr)).isZero();
  }
}
