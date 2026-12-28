package org.matheclipse.core.polynomials;

import java.math.BigInteger;
import static org.matheclipse.core.expression.F.C0;
import static org.matheclipse.core.expression.F.C1;
import static org.matheclipse.core.expression.F.C1D2;
import static org.matheclipse.core.expression.F.C1D3;
import static org.matheclipse.core.expression.F.C2;
import static org.matheclipse.core.expression.F.C3;
import static org.matheclipse.core.expression.F.C4;
import static org.matheclipse.core.expression.F.CI;
import static org.matheclipse.core.expression.F.CN1;
import static org.matheclipse.core.expression.F.CN1D4;
import static org.matheclipse.core.expression.F.CN3;
import static org.matheclipse.core.expression.F.CN4;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Sqrt;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.F.ZZ;
import java.util.Set;
import java.util.TreeSet;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.polynomials.longexponent.ExprMonomial;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomial;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Solve polynomial equations up to fourth degree ( <code>Solve(a*x^4+b*x^3+c*x^2+d*x+e==0,x)</code>
 * ).
 *
 * <p>
 * See <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
 * See <a href= "http://en.wikipedia.org/wiki/Cubic_function#General_formula_of_roots"> Wikipedia -
 * Cubic function</a> See <a href="http://en.wikipedia.org/wiki/Quartic_equation">Wikipedia -
 * Quartic equation</a> <br>
 * TODO not completly tested. Especially if a division through zero occurs.
 */
public class QuarticSolver {

  /**
   * The coefficients of a univariate polynomial of degree at most 4, indexed by the exponent: the
   * coefficient of <code>x^k</code> at position <code>k</code>, <code>0</code> for a missing term.
   *
   * @return <code>null</code> if the polynomial has a term of a higher degree
   */
  public static IExpr[] coefficients(ExprPolynomial polynomial) {
    IExpr[] coefficients = {F.C0, F.C0, F.C0, F.C0, F.C0};
    for (ExprMonomial monomial : polynomial) {
      long exponent = monomial.exponent().getVal(0);
      if (exponent < 0 || exponent > 4) {
        return null;
      }
      coefficients[(int) exponent] = monomial.coefficient();
    }
    return coefficients;
  }
  private final static int QUADRATIC_A = 2;
  private final static int QUADRATIC_B = 1;
  private final static int QUADRATIC_C = 0;
  private final static int QUADRATIC_DISCRIMINANT = 3;
  private final static int QUADRATIC_ROOTS = 4;
  private final static int QUADRATIC_INTERVAL_DATA = 5;

  /** A larger discriminant isn't factored to look for a square. */
  private final static int MAX_SQUARE_LEAFCOUNT = 100;

  public static IASTMutable solve(IExpr exprPoly, IExpr x) throws ArithmeticException {
    return solve(exprPoly, x, true, true);
  }

  public static IAST quadraticIntervalData(IBuiltInSymbol symbol, IExpr exprPoly, IExpr x) {
    IExpr[] parameters = quadraticParameters(symbol, exprPoly, x);
    return (parameters != null) ? (IAST) parameters[QUADRATIC_INTERVAL_DATA] : F.NIL;
  }

  private static IExpr[] quadraticParameters(IBuiltInSymbol symbol, IExpr exprPoly, IExpr x) {
    IExpr[] parameters = new IExpr[] {F.C0, F.C0, F.C0, F.C0, F.C0, F.CEmptyIntervalData};
    if (convert2Coefficients(exprPoly, x, parameters) //
        && !parameters[2].isPossibleZero(true)) {
      // a^2+b*x+c
      IExpr c = parameters[QUADRATIC_C];
      IExpr b = parameters[QUADRATIC_B];
      IExpr a = parameters[QUADRATIC_A];
      IExpr discriminant = quadraticDiscriminant(a, b, c);
      parameters[QUADRATIC_DISCRIMINANT] = discriminant;
      IAST roots = quadraticSolve(a, b, c);
      parameters[QUADRATIC_ROOTS] = roots;

      IBuiltInSymbol relation = symbol;
      if (a.less(F.C0).isTrue()) {
        // a < 0 - parabola opens downwards: compare the negated polynomial with the flipped
        // relation, which has the same roots and discriminant
        relation = flippedRelation(symbol);
      } else if (!a.greater(F.C0).isTrue()) {
        return null;
      }
      // a > 0 - parabola opens upwards - function has minimum value
      if (discriminant.greater(F.C0).isTrue()) {
        // discriminant > 0 - two distinct real roots - the parabola intersects the x-axis at two
        // points
        roots = ascending(roots);
        if (relation == S.Less || relation == S.LessEqual) {
          parameters[QUADRATIC_INTERVAL_DATA] = betweenRoots(roots, relation == S.LessEqual);
        } else if (relation == S.Greater || relation == S.GreaterEqual) {
          parameters[QUADRATIC_INTERVAL_DATA] = outsideRoots(roots, relation == S.GreaterEqual);
        } else if (relation == S.Equal) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.IntervalData(
              F.List(roots.first(), S.LessEqual, S.LessEqual, roots.first()),
              F.List(roots.second(), S.LessEqual, S.LessEqual, roots.second()));
        } else if (relation == S.Unequal) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.IntervalData(
              F.List(F.CNInfinity, S.Less, S.Less, roots.first()),
              F.List(roots.first(), S.Less, S.Less, roots.second()),
              F.List(roots.second(), S.Less, S.Less, F.CInfinity));
        } else {
          return null;
        }
      } else if (discriminant.less(F.C0).isTrue()) {
        // discriminant < 0 - there are no real roots. The parabola does not intersect the x-axis
        // The entire parabola is above the x-axis.
        if (relation == S.Less || relation == S.LessEqual || relation == S.Equal) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.CEmptyIntervalData;
        } else if (relation == S.Greater || relation == S.GreaterEqual
            || relation == S.Unequal) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.CRealsIntervalData;
        } else {
          return null;
        }
      } else if (discriminant.isPossibleZero(true)) {
        // discriminant == 0 - exactly one real root. The parabola touches the x-axis at one point
        // (the vertex is on the x-axis) and is above the x-axis everywhere else
        IExpr root = roots.first();
        if (relation == S.Less) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.CEmptyIntervalData;
        } else if (relation == S.LessEqual) {
          parameters[QUADRATIC_INTERVAL_DATA] = betweenRoots(F.List(root, root), true);
        } else if (relation == S.Greater) {
          parameters[QUADRATIC_INTERVAL_DATA] = outsideRoots(F.List(root, root), false);
        } else if (relation == S.GreaterEqual) {
          parameters[QUADRATIC_INTERVAL_DATA] = F.CRealsIntervalData;
        } else if (relation == S.Equal) {
          parameters[QUADRATIC_INTERVAL_DATA] = betweenRoots(F.List(root, root), true);
        } else if (relation == S.Unequal) {
          parameters[QUADRATIC_INTERVAL_DATA] = outsideRoots(F.List(root, root), false);
        } else {
          return null;
        }
      } else {
        return null;
      }
      return parameters;
    }
    return null;
  }

  /** The relation <code>R'</code> with <code>p R 0</code> equivalent to <code>-p R' 0</code>. */
  private static IBuiltInSymbol flippedRelation(IBuiltInSymbol relation) {
    if (relation == S.Less) {
      return S.Greater;
    } else if (relation == S.LessEqual) {
      return S.GreaterEqual;
    } else if (relation == S.Greater) {
      return S.Less;
    } else if (relation == S.GreaterEqual) {
      return S.LessEqual;
    }
    return relation;
  }

  /** The two real roots <code>{r1, r2}</code> with <code>r1 &lt;= r2</code>. */
  private static IAST ascending(IAST roots) {
    if (roots.argSize() == 2 && roots.first().greater(roots.second()).isTrue()) {
      return F.List(roots.second(), roots.first());
    }
    return roots;
  }

  /**
   * The interval between the two ascending <code>roots</code>.
   *
   * @param closed whether the roots belong to the interval
   */
  private static IAST betweenRoots(IAST roots, boolean closed) {
    IBuiltInSymbol bound = closed ? S.LessEqual : S.Less;
    return F.IntervalData(F.List(roots.first(), bound, bound, roots.second()));
  }

  /**
   * The two intervals below the first and above the second of the two ascending
   * <code>roots</code>.
   *
   * @param closed whether the roots belong to the intervals
   */
  private static IAST outsideRoots(IAST roots, boolean closed) {
    IBuiltInSymbol bound = closed ? S.LessEqual : S.Less;
    return F.IntervalData(//
        F.List(F.CNInfinity, S.Less, bound, roots.first()), //
        F.List(roots.second(), bound, S.Less, F.CInfinity));
  }

  /**
   * The roots <code>(-1)^(2*k/d)</code>, <code>k</code> coprime to <code>d</code>, of a polynomial
   * which is the <code>d</code>-th cyclotomic polynomial up to a rational factor: the roots of
   * <code>z^2+z+1</code> are <code>-(-1)^(1/3)</code> and <code>(-1)^(2/3)</code>.
   *
   * @return {@link F#NIL} if <code>polynomial</code> is no cyclotomic polynomial of an index
   *         greater than 2
   */
  public static IASTMutable cyclotomicRoots(IExpr polynomial, IExpr x) {
    if (!polynomial.isFree(y -> y.isInexactNumber() || y.isComplex()
        || (y.isSymbol() && !y.equals(x)), false)) {
      return F.NIL;
    }
    long d = NumberFieldFactor.cyclotomicIndex(polynomial, x);
    if (d <= 2 || d > Integer.MAX_VALUE) {
      return F.NIL;
    }
    IASTAppendable result = F.ListAlloc((int) d);
    for (long k = 1; k < d; k++) {
      if (java.math.BigInteger.valueOf(k).gcd(java.math.BigInteger.valueOf(d))
          .equals(java.math.BigInteger.ONE)) {
        result.append(EvalEngine.get().evaluate(F.Power(F.CN1, F.QQ(2 * k, d))));
      }
    }
    return result;
  }

  public static IASTMutable solve(IExpr exprPoly, IExpr x, boolean createSet, boolean sort)
      throws ArithmeticException {
    IExpr[] coefficients = new IExpr[] {F.C0, F.C0, F.C0, F.C0, F.C0};
    if (convert2Coefficients(exprPoly, x, coefficients)) {
      return quarticSolve(coefficients[4], coefficients[3], coefficients[2], coefficients[1],
          coefficients[0], createSet, sort);
    }
    return F.NIL;
  }

  private static boolean convert2Coefficients(IExpr exprPoly, IExpr x, IExpr[] coefficients) {
    if (exprPoly instanceof IAST) {
      final IAST ast = (IAST) exprPoly;
      if (ast.isPlus()) {
        for (int i = 1; i < ast.size(); i++) {
          if (!convertTerm2Coefficients(ast.get(i), x, coefficients)) {
            return false;
          }
        }
        return true;
      }
      return convertTerm2Coefficients(ast, x, coefficients);
    }
    return convertTerm2Coefficients(exprPoly, x, coefficients);
  }

  private static boolean convertTerm2Coefficients(final IExpr exprPoly, IExpr x,
      IExpr[] coefficients) {
    if (exprPoly.isFree(x, true)) {
      coefficients[0] = F.eval(F.Plus(coefficients[0], exprPoly));
      return true;
    }
    if (exprPoly instanceof IAST) {
      IAST ast = (IAST) exprPoly;
      if (ast.isTimes()) {
        int exponent = -1;
        IASTAppendable coeff = ast.copyAppendable();
        for (int i = 1; i < ast.size(); i++) {
          IExpr arg = ast.get(i);
          if (arg.isPower()) {
            final IExpr base = arg.base();
            if (x.equals(base)) {
              exponent = arg.exponent().toIntDefault();
              if (exponent < 0 || exponent > 4) {
                return false;
              }
              coeff.remove(i);
              coefficients[exponent] = F.eval(F.Plus(coefficients[exponent], coeff));
              return true;
            }
          } else if (x.equals(arg)) {
            coeff.remove(i);
            coefficients[1] = F.eval(F.Plus(coefficients[1], coeff));
            return true;
          }
        }
        return true;
      } else if (ast.isPower()) {
        final IExpr temp = ast.arg1();
        if (x.equals(temp)) {
          int exponent = ast.exponent().toIntDefault();
          if (exponent < 0 || exponent > 4) {
            return false;
          }
          coefficients[exponent] = F.eval(F.Plus(coefficients[exponent], F.C1));
          return true;
        }
      }
    } else if (exprPoly instanceof ISymbol) {
      if (x.equals(exprPoly)) {
        coefficients[1] = F.eval(F.Plus(coefficients[1], F.C1));
        return true;
      }
    }
    return false;
  }

  public static IAST quarticSolveN(IExpr a, IExpr b, IExpr c, IExpr d, IExpr e) {
    return (IAST) EvalEngine.get().evalN(quarticSolve(a, b, c, d, e));
  }

  /**
   * <code>Solve(a*x^4+b*x^3+c*x^2+d*x+e==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quartic_equation">Wikipedia - Quartic equation</a>
   *
   * @param a coefficient for <code>x^4</code>
   * @param b coefficient for <code>x^3</code>
   * @param c coefficient for <code>x^2</code>
   * @param d coefficient for <code>x</code>
   * @param e coefficient for <code>1</code>
   * @return
   */
  public static IASTAppendable quarticSolve(IExpr a, IExpr b, IExpr c, IExpr d, IExpr e) {
    return quarticSolve(a, b, c, d, e, true, true);
  }

  /**
   * <code>Solve(a*x^4+b*x^3+c*x^2+d*x+e==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quartic_equation">Wikipedia - Quartic equation</a>
   *
   * @param a coefficient for <code>x^4</code>
   * @param b coefficient for <code>x^3</code>
   * @param c coefficient for <code>x^2</code>
   * @param d coefficient for <code>x</code>
   * @param e coefficient for <code>1</code>
   * @param createSet delete duplicates from result list
   * @return
   */
  public static IASTAppendable quarticSolve(IExpr a, IExpr b, IExpr c, IExpr d, IExpr e,
      boolean createSet, boolean sort) {
    if (a.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      return cubicSolve(b, c, d, e, null, createSet, sort);
    } else {
      if (e.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return cubicSolve(a, b, c, d, C0, createSet, sort);
      }
      if (b.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)
          && d.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return biQuadraticSolve(a, c, e, null, createSet, sort);
      }
      IExpr temp = a.subtract(e);
      if (temp.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        temp = b.subtract(d);
        if (temp.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
          return quasiSymmetricQuarticSolve(a, b, c, createSet, sort);
        }
      }
      // -3*b^2/(8*a^2) + c/a
      IExpr alpha = F.eval(Plus(Times(CN3, Power(b, C2), Power(Times(ZZ(8L), Power(a, C2)), CN1)),
          Times(c, Power(a, CN1))));
      // b^3/(8*a^3) - b*c/(2*a^2) + d/a
      IExpr beta = F.eval(Plus(Times(Power(b, C3), Power(Times(ZZ(8L), Power(a, C3)), CN1)),
          Times(CN1, b, c, Power(Times(C2, Power(a, C2)), CN1)), Times(d, Power(a, CN1))));
      // -3*b^4/(256*a^4) + b^2*c/(16*a^3) - b*d/(4*a^2) + e/a
      IExpr gamma = F.eval(Plus(Times(CN3, Power(b, C4), Power(Times(ZZ(256L), Power(a, C4)), CN1)),
          Times(Power(b, C2), c, Power(Times(ZZ(16L), Power(a, C3)), CN1)),
          Times(CN1, b, d, Power(Times(C4, Power(a, C2)), CN1)), Times(e, Power(a, CN1))));
      if (beta.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        // -1/4 * b/a
        return biQuadraticSolve(C1, alpha, gamma, Times(CN1D4, b, Power(a, CN1)), createSet, sort);
      }

      // return depressedQuarticSolve(a, b, alpha, beta, gamma);
      IASTAppendable result = F.ListAlloc(6);

      // c^2 - 3*b*d + 12*a*e
      IExpr delta0 = F.eval(Plus(Power(c, C2), Times(CN1, C3, b, d), Times(ZZ(12L), a, e)));
      // 2*c^3 - 9*b*c*d + 27*a*d^2 + 27*b^2*e - 72*a*c*e
      IExpr delta1 = F.eval(Plus(Times(C2, Power(c, C3)), Times(CN1, ZZ(9L), b, c, d),
          Times(ZZ(27L), a, Power(d, C2)), Times(ZZ(27L), Power(b, C2), e),
          Times(CN1, ZZ(72L), a, c, e)));
      // (delta1 + Sqrt[delta1^2-4*delta0^3])^(1/3)
      IExpr delta3 = F.eval(Power(
          Plus(delta1, Sqrt(Plus(Power(delta1, C2), Times(CN1, C4, Power(delta0, C3))))), C1D3));

      // the four roots -b/(4 a) +/- s/2 +/- Sqrt[t -/+ u/(4 s)]/2 with
      // s = Sqrt[b^2/(4 a^2) - (2 c)/(3 a) + (2^(1/3) delta0)/(3 a delta3) + delta3/(3 2^(1/3) a)],
      // t = b^2/(2 a^2) - (4 c)/(3 a) - (2^(1/3) delta0)/(3 a delta3) - delta3/(3 2^(1/3) a),
      // u = -(b^3/a^3) + (4 b c)/a^2 - (8 d)/a
      IExpr s = Sqrt(Plus(Times(Power(b, C2), Power(Times(C4, Power(a, C2)), CN1)),
          Times(CN1, C2, c, Power(Times(C3, a), CN1)),
          Times(Power(C2, C1D3), delta0, Power(Times(C3, a, delta3), CN1)),
          Times(delta3, Power(Times(C3, Power(C2, C1D3), a), CN1))));
      IExpr u = Plus(Times(CN1, Power(b, C3), Power(Power(a, C3), CN1)),
          Times(C4, b, c, Power(Power(a, C2), CN1)), Times(CN1, ZZ(8L), d, Power(a, CN1)));
      IExpr uOver4s = Power(Times(C4, s), CN1);
      for (int sign1 = -1; sign1 <= 1; sign1 += 2) {
        // the sign of s/2 is the opposite of the sign of u/(4 s)
        IExpr sqrtT = Sqrt(Plus(Times(Power(b, C2), Power(Times(C2, Power(a, C2)), CN1)),
            Times(CN1, C4, c, Power(Times(C3, a), CN1)),
            Times(CN1, Power(C2, C1D3), delta0, Power(Times(C3, a, delta3), CN1)),
            Times(CN1, delta3, Power(Times(C3, Power(C2, C1D3), a), CN1)),
            sign1 < 0 ? Times(CN1, u, uOver4s) : Times(u, uOver4s)));
        IExpr halfS = sign1 < 0 ? Times(CN1, C1D2, s) : Times(C1D2, s);
        result.append(Plus(Times(CN1, b, Power(Times(C4, a), CN1)), halfS,
            Times(CN1, C1D2, sqrtT)));
        result.append(Plus(Times(CN1, b, Power(Times(C4, a), CN1)), halfS, Times(C1D2, sqrtT)));
      }
      if (createSet) {
        return createSet(result);
      }
      return evalAndSort(result, sort);
    }
  }

  /**
   * <code>Solve(a*x^3+b*x^2+c*x+d==0,x)</code>. See
   * <a href= "http://en.wikipedia.org/wiki/Cubic_function#General_formula_of_roots"> Wikipedia -
   * Cubic function</a>
   *
   * @param a coefficient for <code>x^3</code>
   * @param b coefficient for <code>x^2</code>
   * @param c coefficient for <code>x</code>
   * @param d coefficient for <code>1</code>
   * @param additionalSolution ann additional solution, which should be appended to the result
   * @return
   */
  public static IASTAppendable cubicSolve(IExpr a, IExpr b, IExpr c, IExpr d,
      IExpr additionalSolution) {
    return cubicSolve(a, b, c, d, additionalSolution, true, true);
  }

  /**
   * The invariants of the cubic <code>a*x^3 + b*x^2 + c*x + d</code>.
   *
   * @return <code>{discriminant, delta0, delta1, delta1 + Sqrt(delta1^2-4*delta0^3), delta3}</code>
   *         with <code>delta3</code> the cube root of the fourth entry; the other branch of the
   *         square root is taken if the first one gives zero
   */
  public static IExpr[] cubicInvariants(IExpr a, IExpr b, IExpr c, IExpr d) {
    // 18*a*b*c*d-4*b^3*d+b^2*c^2-4*a*c^3-27*a^2*d^2
    IExpr discriminant = F.eval(Plus(Times(ZZ(18L), a, b, c, d), Times(CN4, Power(b, C3), d),
        Times(Power(b, C2), Power(c, C2)), Times(CN4, a, Power(c, C3)),
        Times(ZZ(-27L), Power(a, C2), Power(d, C2))));
    // b^2 - 3*a*c
    IExpr delta0 = F.eval(Plus(Power(b, C2), Times(CN1, C3, a, c)));
    // (-2)*b^3 + 9*a*b*c - 27*a^2*d
    IExpr delta1 = F.eval(Plus(Times(ZZ(-2L), Power(b, C3)), Times(ZZ(9L), a, b, c),
        Times(CN1, ZZ(27L), Power(a, C2), d)));

    // the discriminant term inside the square root
    IExpr discriminantTerm = Plus(Power(delta1, C2), Times(CN1, C4, Power(delta0, C3)));
    // (delta1 + Sqrt[delta1^2-4*delta0^3])
    IExpr argDelta3 = F.eval(Plus(delta1, Sqrt(discriminantTerm)));
    // Prevent cancellation or selecting the zero-root.
    // If the positive branch of the resolvent evaluates to 0, use the negative branch.
    if (argDelta3.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      argDelta3 = F.eval(Plus(delta1, Times(CN1, Sqrt(discriminantTerm))));
    }
    IExpr delta3 = F.eval(Power(argDelta3, C1D3));
    return new IExpr[] {discriminant, delta0, delta1, argDelta3, delta3};
  }

  /**
   * <code>Solve(a*x^3+b*x^2+c*x+d==0,x)</code>. See
   * <a href= "http://en.wikipedia.org/wiki/Cubic_function#General_formula_of_roots"> Wikipedia -
   * Cubic function</a>
   *
   * @param a coefficient for <code>x^3</code>
   * @param b coefficient for <code>x^2</code>
   * @param c coefficient for <code>x</code>
   * @param d coefficient for <code>1</code>
   * @param additionalSolution ann additional solution, which should be appended to the result
   * @return
   */
  public static IASTAppendable cubicSolve(IExpr a, IExpr b, IExpr c, IExpr d,
      IExpr additionalSolution, boolean createSet, boolean sort) {
    if (a.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      return quadraticSolve(b, c, d, additionalSolution, null, createSet, sort);
    } else {
      if (d.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        return quadraticSolve(a, b, c, additionalSolution, C0, createSet, sort);
      }
      IASTAppendable result = F.ListAlloc(4);
      if (additionalSolution != null) {
        result.append(additionalSolution);
      }
      if (isSymbolicCubic(a, b, c, d)) {
        // the order of the roots of the formula is kept
        result.appendArgs(symbolicCubicRoots(a, b, c, d));
        return result;
      }
      appendCubicRoots(result, a, b, c, d, cubicInvariants(a, b, c, d), true);
      if (createSet) {
        return createSet(result);
      }
      return evalAndSort(result, sort);
    }
  }

  /**
   * Test if the cubic has symbolic exact coefficients and is more than a binomial
   * <code>a*x^3 + d</code>, whose roots are solved by isolating the power.
   */
  public static boolean isSymbolicCubic(IExpr a, IExpr b, IExpr c, IExpr d) {
    if (b.isZero() && c.isZero()) {
      return false;
    }
    IAST coefficients = F.List(a, b, c, d);
    return coefficients.exists(x -> !x.isNumericFunction())
        && coefficients.isFree(x -> x.isInexactNumber(), true);
  }

  /**
   * The integer content <code>k</code> of an expanded polynomial and the polynomial divided by it.
   *
   * @return <code>{k, rest}</code>, or {@link F#NIL} if the content is a unit or
   *         <code>polynomial</code> is no sum
   */
  private static IAST integerContent(IExpr polynomial, EvalEngine engine) {
    IExpr terms = engine.evaluate(F.FactorTerms(polynomial));
    if (!terms.isTimes() || !terms.first().isInteger()
        || ((IInteger) terms.first()).abs().isOne()) {
      return F.NIL;
    }
    return F.List(terms.first(), engine.evaluate(F.Expand(((IAST) terms).rest().oneIdentity1())));
  }

  /**
   * The roots of the cubic <code>a*x^3 + b*x^2 + c*x + d</code> with symbolic coefficients by
   * Cardano's formula: with <code>p = 3*a*c - b^2</code>,
   * <code>q = -2*b^3 + 9*a*b*c - 27*a^2*d</code> and
   * <code>C = (q + Sqrt(4*p^3 + q^2))^(1/3)</code>
   *
   * <pre>
   * x1 = -b/(3*a) - 2^(1/3)*p/(3*a*C) + C/(3*2^(1/3)*a)
   * x2 = -b/(3*a) + (1 + I*Sqrt(3))*p/(3*2^(2/3)*a*C) - (1 - I*Sqrt(3))*C/(6*2^(1/3)*a)
   * x3 = -b/(3*a) + (1 - I*Sqrt(3))*p/(3*2^(2/3)*a*C) - (1 + I*Sqrt(3))*C/(6*2^(1/3)*a)
   * </pre>
   *
   * <p>
   * A radicand with an integer content <code>k</code> is written
   * <code>m*Sqrt(s)*Sqrt(rest)</code> with <code>k = m^2*s</code>, and the common factor of
   * <code>q</code> and <code>m</code> leaves the cube root. If <code>p</code> vanishes the cubic is
   * a shifted cube and <code>C</code> is the cube root of <code>2*q</code>.
   */
  public static IAST symbolicCubicRoots(IExpr a, IExpr b, IExpr c, IExpr d) {
    final EvalEngine engine = EvalEngine.get();
    IExpr p = engine.evaluate(F.Expand(Plus(Times(C3, a, c), Times(CN1, Power(b, C2)))));
    IExpr q = engine.evaluate(F.Expand(Plus(Times(ZZ(-2L), Power(b, C3)), Times(ZZ(9L), a, b, c),
        Times(ZZ(-27L), Power(a, C2), d))));
    IExpr cubeRoot;
    if (p.isZero()) {
      IExpr twice = engine.evaluate(F.Expand(Times(C2, q)));
      IAST content = integerContent(twice, engine);
      if (content.isNIL()) {
        cubeRoot = Power(twice, C1D3);
      } else {
        IInteger k = (IInteger) content.arg1();
        IExpr rest = k.isNegative() ? F.Negate(content.arg2()) : content.arg2();
        cubeRoot = Times(Power(k.abs(), C1D3), Power(engine.evaluate(F.Expand(rest)), C1D3));
      }
    } else {
      cubeRoot = cardanoRadical(p, q, engine);
    }
    IExpr shift = Times(CN1, b, Power(Times(C3, a), CN1));
    IExpr minusISqrt3 = Plus(C1, Times(CN1, CI, Sqrt(C3)));
    IExpr plusISqrt3 = Plus(C1, Times(CI, Sqrt(C3)));
    IExpr denominatorCube = Power(Times(ZZ(6L), Power(C2, C1D3), a), CN1);
    IExpr denominatorP = Power(Times(C3, Power(C2, F.QQ(2L, 3L)), a, cubeRoot), CN1);
    return F.List(
        engine.evaluate(Plus(shift, Times(CN1, Power(C2, C1D3), p, Power(Times(C3, a, cubeRoot), CN1)),
            Times(cubeRoot, Power(Times(C3, Power(C2, C1D3), a), CN1)))),
        engine.evaluate(Plus(shift, Times(plusISqrt3, p, denominatorP),
            Times(CN1, minusISqrt3, cubeRoot, denominatorCube))),
        engine.evaluate(Plus(shift, Times(minusISqrt3, p, denominatorP),
            Times(CN1, plusISqrt3, cubeRoot, denominatorCube))));
  }

  /** The cube root <code>C = (q + Sqrt(4*p^3 + q^2))^(1/3)</code> of Cardano's formula. */
  private static IExpr cardanoRadical(IExpr p, IExpr q, EvalEngine engine) {
    IExpr radicand = engine.evaluate(Plus(Times(C4, Power(p, C3)), Power(q, C2)));
    // the radicand is expanded unless that makes it clearly bigger
    IExpr expanded = engine.evaluate(F.Expand(radicand));
    boolean expand = expanded.leafCount() - radicand.leafCount() <= 2;
    IExpr radical = Sqrt(expand ? expanded : radicand);
    long scale = 1L;
    IAST content = expand ? integerContent(expanded, engine) : F.NIL;
    long k = content.isPresent() ? content.arg1().toLongDefault() : Config.INVALID_LONG;
    if (k != Config.INVALID_LONG) {
      long squareFree = Math.abs(k);
      for (long f = 2L; f <= 1000L && f * f <= squareFree; f++) {
        while (squareFree % (f * f) == 0L) {
          squareFree /= f * f;
          scale *= f;
        }
      }
      IExpr rest = k < 0L ? Times(CN1, content.arg2()) : content.arg2();
      radical = Times(Sqrt(ZZ(squareFree)), Sqrt(rest));
    }
    // the factor of q and of the scale of the radical leaves the cube root
    IAST qContent = q.isInteger() ? F.List(q) : integerContent(q, engine);
    long common = qContent.isNIL() ? 1L
        : java.math.BigInteger.valueOf(scale)
            .gcd(((IInteger) qContent.arg1()).toBigNumerator()).longValue();
    IExpr inner = engine.evaluate(Plus(F.Expand(Times(q, F.QQ(1L, common))),
        Times(ZZ(scale / common), radical)));
    return engine.evaluate(Times(Power(ZZ(common), C1D3), Power(inner, C1D3)));
  }

  /**
   * Append the roots of the cubic <code>a*x^3 + b*x^2 + c*x + d</code>: a triple root, a double and
   * a simple root, or the three roots of Cardano's formula.
   *
   * @param invariants the result of {@link #cubicInvariants(IExpr, IExpr, IExpr, IExpr)}
   * @param withMultiplicity append a triple root three times and a double root twice
   */
  public static void appendCubicRoots(IASTAppendable result, IExpr a, IExpr b, IExpr c, IExpr d,
      IExpr[] invariants, boolean withMultiplicity) {
    IExpr discriminant = invariants[0];
    IExpr delta0 = invariants[1];
    IExpr argDelta3 = invariants[3];
    IExpr delta3 = invariants[4];

    IAST value = Times(CN1, b, Power(Times(C3, a), CN1));
    if (discriminant.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
      if (delta0.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE)) {
        // the three roots are equal
        // (-b)/(3*a)
        result.append(value);
        if (withMultiplicity) {
          result.append(value);
          result.append(value);
        }
      } else {
        // the double root
        // (9*a*d-b*c)/(2*delta0)
        IASTMutable doubledRoot =
            Times(Plus(Times(ZZ(9L), a, d), Times(CN1, b, c)), Power(Times(C2, delta0), CN1));
        result.append(doubledRoot);
        if (withMultiplicity) {
          result.append(doubledRoot);
        }
        // and a simple root
        // (4*a*b*c-9*a^2*d-b^3)/(a*delta0)
        result.append(Times(Plus(Times(C4, a, b, c), Times(CN1, ZZ(9L), Power(a, C2), d),
            Times(CN1, Power(b, C3))), Power(Times(a, delta0), CN1)));
      }
    } else {
      // -(b/(3*a)) - (2^(1/3) (-delta0))/(3*a*delta3) +
      // delta3/(3*2^(1/3)*a)
      result.append(Plus(b.negate().times(C3.times(a).power(CN1)),
          Times(Power(C2, C1D3), delta0, Power(Times(C3, a, delta3), CN1)),
          Times(Power(argDelta3.timesDistributed(C1D2), C1D3), C3.times(a).power(CN1))));

      // -(b/(3*a)) + ((1 + I Sqrt[3]) (-delta0))/(3*2^(2/3)*a*delta3)
      // - ((1 - I Sqrt[3]) delta3)/(6*2^(1/3)*a)
      result.append(Plus(value,
          Times(Plus(C1, Times(CI, Sqrt(C3))), CN1, delta0,
              Power(Times(C3, Power(C2, F.QQ(2L, 3L)), a, delta3), CN1)),
          Times(CN1, Plus(C1, Times(CN1, CI, Sqrt(C3))), delta3,
              Power(Times(ZZ(6L), Power(C2, C1D3), a), CN1))));

      // -(b/(3*a)) + ((1 - I Sqrt[3]) (-delta0))/(3*2^(2/3)*a*delta3)
      // - ((1 + I Sqrt[3]) delta3)/(6*2^(1/3)*a)
      result.append(Plus(value,
          Times(Plus(C1, Times(CN1, CI, Sqrt(C3))), CN1, delta0,
              Power(Times(C3, Power(C2, F.QQ(2L, 3L)), a, delta3), CN1)),
          Times(CN1, Plus(C1, Times(CI, Sqrt(C3))), delta3,
              Power(Times(ZZ(6L), Power(C2, C1D3), a), CN1))));
    }
  }

  public static IASTAppendable createSet(IASTAppendable result) {
    Set<IExpr> set1 = new TreeSet<IExpr>();
    for (int i = 1; i < result.size(); i++) {
      IExpr temp = result.get(i);
      temp = F.eval(temp);
      if (!temp.isIndeterminate()) {
        set1.add(temp);
        continue;
      }
    }
    result = F.ListAlloc(set1.size());
    for (IExpr e : set1) {
      result.append(e);
    }
    return result;
  }

  public static IASTAppendable evalAndSort(IASTAppendable result, boolean sort) {
    int i = 1;
    while (i < result.size()) {
      IExpr temp = result.get(i);
      if (temp.isTimes2() && temp.second().isPlus()) {
        IExpr f = F.FactorTerms.ofNIL(EvalEngine.get(), temp.second());
        if (f.isPresent()) {
          temp = F.Times(temp.first(), f);
        }
      }
      temp = F.eval(temp);
      if (temp.isIndeterminate()) {
        result.remove(i);
        continue;
      }
      result.set(i, temp);
      i++;
    }
    if (sort) {
      result.sortInplace();
    }
    return result;
  }

  /**
   * <code>true</code> if the discriminant <code>b^2-4*a*c</code> of a quadratic with machine
   * coefficients is not larger than the rounding error of <code>b^2</code> and <code>4*a*c</code>:
   * the quadratic has a double root.
   *
   * @param discriminant the size of the computed discriminant
   * @param scale <code>|b^2| + |4*a*c|</code>
   */
  public static boolean isRoundingNoise(double discriminant, double scale) {
    return Math.abs(discriminant) <= 8.0 * Math.ulp(1.0) * scale;
  }

  /**
   * <code>true</code> if the machine number <code>discriminant</code> of <code>a*x^2+b*x+c</code>
   * is not larger than the rounding error of <code>b^2</code> and <code>4*a*c</code>.
   */
  private static boolean isRoundingNoise(IExpr discriminant, IExpr a, IExpr b, IExpr c) {
    if (!discriminant.isMachineNumber()) {
      return false;
    }
    try {
      double scale = F.eval(F.Plus(F.Abs(F.Sqr(b)), F.Abs(F.Times(F.C4, a, c)))).evalf();
      return isRoundingNoise(F.eval(F.Abs(discriminant)).evalf(), scale);
    } catch (RuntimeException rex) {
      return false;
    }
  }

  /**
   * <code>Solve(a*x^2+b*x+c==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
   *
   * @param a
   * @param b
   * @param c
   * @return
   */
  public static IASTAppendable quadraticSolve(IExpr a, IExpr b, IExpr c) {
    return quadraticSolve(a, b, c, null, null, true, false);
  }

  /**
   * <code>Solve(a*x^2+b*x+c==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
   *
   * @param a
   * @param b
   * @param c
   * @param createSet
   * @return
   */
  public static IASTAppendable quadraticSolve(IExpr a, IExpr b, IExpr c, boolean createSet) {
    return quadraticSolve(a, b, c, null, null, createSet, true);
  }

  /**
   * <code>Solve(a*x^2+b*x+c==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
   *
   * @param a
   * @param b
   * @param c
   * @param createSet
   * @param sort the result
   * @return
   */
  public static IASTAppendable quadraticSolve(IExpr a, IExpr b, IExpr c, boolean createSet,
      boolean sort) {
    return quadraticSolve(a, b, c, null, null, createSet, sort);
  }

  /**
   * <code>Solve(a*x^2+b*x+c==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
   *
   * @param a coefficient for <code>x^2</code>
   * @param b coefficient for <code>x</code>
   * @param c coefficient for <code>1</code>
   * @param solution1 possible first solution from
   *        {@link #cubicSolve(IExpr, IExpr, IExpr, IExpr, IExpr)}
   * @param solution2 possible second solution from
   *        {@link #cubicSolve(IExpr, IExpr, IExpr, IExpr, IExpr)}
   */
  public static IASTAppendable quadraticSolve(IExpr a, IExpr b, IExpr c, IExpr solution1,
      IExpr solution2) {
    return quadraticSolve(a, b, c, solution1, solution2, true, true);
  }

  /**
   * <code>Solve(a*x^2+b*x+c==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quadratic_equation">Wikipedia - Quadratic equation</a>
   *
   * @param a coefficient for <code>x^2</code>
   * @param b coefficient for <code>x</code>
   * @param c coefficient for <code>1</code>
   * @param solution1 possible first solution from
   *        {@link #cubicSolve(IExpr, IExpr, IExpr, IExpr, IExpr)}
   * @param solution2 possible second solution from
   *        {@link #cubicSolve(IExpr, IExpr, IExpr, IExpr, IExpr)}
   * @param createSet delete duplicate values in the result
   * @param sort sort the result values
   */
  public static IASTAppendable quadraticSolve(IExpr a, IExpr b, IExpr c, IExpr solution1,
      IExpr solution2, boolean createSet, boolean sort) {
    IASTAppendable result = F.ListAlloc(5);
    if (solution1 != null) {
      result.append(solution1);
    }
    if (solution2 != null) {
      result.append(solution2);
    }
    if (!isZeroCoefficient(a)) {
      if (isZeroCoefficient(c)) {
        result.append(F.C0);
        if (isZeroCoefficient(b)) {
          result.append(F.C0);
        } else {
          result.append(F.Times(F.CN1, b, Power(a, -1L)));
        }
      } else {
        if (isZeroCoefficient(b)) {
          // a*x^2 + c == 0
          IExpr rhs = S.Divide.of(F.Negate(c), a);
          IExpr negExpr = AbstractFunctionEvaluator.getNormalizedNegativeExpression(rhs);
          if (negExpr.isPresent()) {
            IExpr numerator = surdSqrt(S.Numerator.of(negExpr));
            IExpr denominator = surdSqrt(S.Denominator.of(negExpr));
            IExpr numeratorDenominator = S.Divide.of(numerator, denominator);
            result.append(F.CNI.times(numeratorDenominator));
            result.append(F.CI.times(numeratorDenominator));
          } else {
            IExpr numerator = surdSqrt(S.Numerator.of(rhs));
            IExpr denominator = surdSqrt(S.Denominator.of(rhs));
            IExpr numeratorDenominator = S.Divide.of(numerator, denominator);
            result.append(F.CN1.times(numeratorDenominator));
            result.append(numeratorDenominator);
          }
        } else if (isInexactCoefficients(a, b, c)) {
          // -b+Sqrt(b^2-4*a*c) cancels where b^2 is much larger than 4*a*c: the root of the
          // larger size is q/a with q = -(b+Sign(b)*Sqrt(b^2-4*a*c))/2, the other one c/q
          final IExpr discriminant = F.eval(quadraticDiscriminant(a, b, c));
          if (isRoundingNoise(discriminant, a, b, c)) {
            // a double root: the rounding of b^2-4*a*c would split it by about the square root
            // of the machine epsilon
            final IExpr root = F.eval(F.Divide(F.Negate(b), F.Times(F.C2, a)));
            result.append(root);
            result.append(root);
            return createSet ? createSet(result) : evalAndSort(result, sort);
          }
          final IExpr root = F.eval(F.Sqrt(discriminant));
          final boolean plus = !F.eval(F.Re(F.Times(F.Conjugate(b), root))).isNegative();
          final IExpr q = F.eval(F.Times(F.CN1D2, F.Plus(b, plus ? root : F.Negate(root))));
          result.append(F.eval(F.Divide(q, a)));
          result.append(F.eval(F.Divide(c, q)));
        } else {
          IExpr discriminant = quadraticDiscriminant(a, b, c);
          IExpr polynomialRoot = polynomialSquareRoot(discriminant);
          if (polynomialRoot.isPresent()) {
            // both roots are rational in the parameters, and no branch of the root matters
            IExpr minusB = b.negate();
            IExpr denominator = a.times(F.C2);
            result.append(F.Together(F.Divide(Plus(minusB, polynomialRoot), denominator)));
            result.append(F.Together(F.Divide(Plus(minusB, polynomialRoot.negate()), denominator)));
            return createSet ? createSet(result) : evalAndSort(result, sort);
          }
          discriminant = sqrtOfDiscriminant(discriminant);
          IExpr power = a.times(F.C2).inverse();
          IExpr t2 = F.NIL;
          if (power.isNumber() && b.isNumber()) {
            t2 = power.times(b.negate());
          }
          if (t2.isInteger()) {
            result.append(Plus(t2, Times(power, discriminant)));
            result.append(Plus(t2, Times(power, discriminant.negate())));
          } else {
            // (-b + Sqrt[d])/(2 a) over one line with a factor
            // both terms share moved in front: 1/3 (1 - I Sqrt[11]), not 1/6 (2 - 2 I Sqrt[11])
            IExpr minusB = b.negate();
            // the root evaluated, so that Sqrt(-44) shows its factor 2*I*Sqrt(11)
            IExpr root = F.eval(discriminant);
            if (hasNumberTimesSum(minusB)) {
              // 1-2*(-100-a) is 201+2*a
              minusB = F.evalExpand(minusB);
            }
            long common = commonIntegerFactor(minusB, root);
            if (common > 1) {
              IInteger factor = F.ZZ(common);
              power = power.times(factor);
              minusB = minusB.divide(factor);
              discriminant = root.divide(factor);
            }
            result.append(Times(power, Plus(minusB, discriminant)));
            result.append(Times(power, Plus(minusB, discriminant.negate())));
          }
        }
        if (createSet) {
          return createSet(result);
        }
        return evalAndSort(result, sort);
      }
    } else {
      if (!isZeroCoefficient(b)) {
        if (b.isPlus() && ((IAST) b).forAll(x -> x.isNegativeSigned())) {
          // -b/(-1-a) is b/(1+a)
          result.append(Times(c, Power(F.evalExpand(F.Negate(b)), -1L)));
        } else {
          result.append(Times(CN1, c, Power(b, -1L)));
        }
      }
    }
    if (createSet) {
      return createSet(result);
    }
    return evalAndSort(result, sort);
  }

  /**
   * Whether a coefficient of the polynomial is zero: a number only if it is - the term
   * <code>1.0*^-20*x^2</code> is a term of the polynomial -, an expression if it may be zero.
   */
  private static boolean isZeroCoefficient(IExpr coefficient) {
    return coefficient.isNumber() ? coefficient.isZero()
        : coefficient.isPossibleZero(false, Config.SPECIAL_FUNCTIONS_TOLERANCE);
  }

  /** Whether the coefficients are numbers, one of them inexact. */
  private static boolean isInexactCoefficients(IExpr a, IExpr b, IExpr c) {
    return a.isNumber() && b.isNumber() && c.isNumber()
        && (a.isInexactNumber() || b.isInexactNumber() || c.isInexactNumber());
  }

  /** Whether a term is a number times a sum, as in <code>1-2*(-100-a)</code>. */
  private static boolean hasNumberTimesSum(IExpr expr) {
    if (expr.isPlus()) {
      return ((IAST) expr).exists(x -> isNumberTimesSum(x));
    }
    return isNumberTimesSum(expr);
  }

  private static boolean isNumberTimesSum(IExpr expr) {
    return expr.isAST(S.Times, 3) && expr.first().isRational() && expr.second().isPlus();
  }

  /**
   * The greatest common divisor of the integer factors in front of two terms - 2 for <code>2</code>
   * and <code>2*I*Sqrt(11)</code> - or 1 when either has none.
   */
  private static long commonIntegerFactor(IExpr term1, IExpr term2) {
    long factor1 = integerFactor(term1);
    long factor2 = integerFactor(term2);
    if (factor1 <= 1 || factor2 <= 1) {
      return 1;
    }
    return BigInteger.valueOf(factor1).gcd(BigInteger.valueOf(factor2)).longValue();
  }

  /** The integer in front of a term, taken positive; 1 when there is none or it is too big. */
  private static long integerFactor(IExpr term) {
    IExpr number = term;
    if (term.isTimes()) {
      number = term.first();
    }
    if (number.isComplex() && ((IComplex) number).re().isZero()) {
      number = ((IComplex) number).im();
    }
    if (number.isInteger()) {
      long value = Math.abs(((IInteger) number).toLongDefault(1));
      return value > 0 ? value : 1;
    }
    return 1;
  }

  private static IExpr quadraticDiscriminant(IExpr a, IExpr b, IExpr c) {
    return F.evalExpand(Plus(F.Sqr(b), a.times(c).times(F.C4).negate()));
  }

  /**
   * The square root of a discriminant with the square number which divides all terms in front:
   * <code>2*Sqrt(-4+b^2)</code> for <code>-16+4*b^2</code>.
   */
  private static IExpr sqrtOfDiscriminant(IExpr discriminant) {
    if (discriminant.isPlus()) {
      BigInteger content = BigInteger.ZERO;
      for (IExpr term : (IAST) discriminant) {
        content = content.gcd(BigInteger.valueOf(integerFactor(term)));
      }
      final IExpr root = F.eval(F.Sqrt(F.ZZ(content)));
      final IExpr factor = root.isTimes() ? root.first() : root;
      if (factor.isInteger() && !factor.isOne()) {
        return F.Times(factor, F.Sqrt(F.evalExpand(F.Divide(discriminant, F.Sqr(factor)))));
      }
    }
    return discriminant.sqrt();
  }

  /**
   * The polynomial <code>r</code> with <code>r^2 == discriminant</code> for a discriminant in
   * parameters, like <code>2*a-b</code> for <code>4*a^2-4*a*b+b^2</code>.
   *
   * @return {@link F#NIL} if the discriminant isn't such a square
   */
  private static IExpr polynomialSquareRoot(IExpr discriminant) {
    if (!discriminant.isPlus() || discriminant.leafCount() > MAX_SQUARE_LEAFCOUNT
        || discriminant.isNumericFunction(true) || !discriminant.isPolynomialStruct()) {
      return F.NIL;
    }
    IExpr factored = S.Factor.of(discriminant);
    IAST factors = factored.isTimes() ? (IAST) factored : F.Times(factored);
    IASTAppendable root = F.TimesAlloc(factors.argSize());
    for (int i = 1; i < factors.size(); i++) {
      IExpr factor = factors.get(i);
      if (factor.isRational() && factor.isPositive()) {
        IExpr numberRoot = F.eval(F.Sqrt(factor));
        if (!numberRoot.isRational()) {
          return F.NIL;
        }
        root.append(numberRoot);
      } else if (factor.isEvenIntegerPower() && factor.exponent().isPositive()) {
        root.append(F.Power(factor.base(), ((IInteger) factor.exponent()).div(F.C2)));
      } else {
        return F.NIL;
      }
    }
    return F.eval(root);
  }

  private static IExpr surdSqrt(IExpr arg) {
    if (arg.isTimes()) {
      IAST times = (IAST) arg;
      for (int i = 1; i < times.size(); i++) {
        IExpr x = times.get(i);
        if (x.isPower() && x.exponent().isReal()) {
          if (x.exponent().isEvenResult()) {
            IASTAppendable res1 = F.TimesAlloc(times.size());
            res1.appendArgs(times, i);
            IASTAppendable res2 = F.Times();
            res2.append(F.Power(x.base(), F.Divide(x.exponent(), F.C2)));
            for (int j = i + 1; j < times.size(); j++) {
              x = times.get(j);
              if (x.isPower() && x.exponent().isReal() && x.exponent().isEvenResult()) {
                res2.append(F.Power(x.base(), F.Divide(x.exponent(), F.C2)));
              } else {
                res1.append(x);
              }
            }
            return F.Times(res2, F.Sqrt(res1));
          }
        }
      }
    } else if (arg.isPower() && arg.exponent().isReal()) {
      IAST x = (IAST) arg;
      if (x.exponent().isEvenResult()) {
        return F.Power(x.base(), F.Divide(x.exponent(), F.C2));
      }
    }
    return F.Sqrt(arg);
  }

  /**
   * Solve the bi-quadratic expression. <code>Solve(a*x^4+bc*x^2+e==0,x)</code>.
   *
   * <p>
   * See Bronstein 1.6.2.4
   *
   * @param a
   * @param c
   * @param e
   * @param sum
   * @return
   */
  public static IASTAppendable biQuadraticSolve(IExpr a, IExpr c, IExpr e, IExpr sum) {
    return biQuadraticSolve(a, c, e, sum, true, true);
  }

  /**
   * Solve the bi-quadratic expression. <code>Solve(a*x^4+bc*x^2+e==0,x)</code>.
   *
   * <p>
   * See Bronstein 1.6.2.4
   *
   * @param a
   * @param c
   * @param e
   * @param sum
   * @param createSet
   * @return
   */
  public static IASTAppendable biQuadraticSolve(IExpr a, IExpr c, IExpr e, IExpr sum,
      boolean createSet, boolean sort) {
    IASTAppendable result = F.ListAlloc(4);
    // Sqrt[c^2-4*a*e]
    IExpr sqrt = F.eval(Sqrt(Plus(Power(c, C2), Times(CN1, C4, a, e))));

    // (-c+sqrt)/(2*a)
    IExpr y1 = Times(Plus(Times(CN1, c), sqrt), Power(Times(C2, a), CN1));

    // -(c+sqrt)/(2*a)
    IExpr y2 = Times(CN1, Plus(c, sqrt), Power(Times(C2, a), CN1));
    if (sum == null) {
      result.append(Sqrt(y1));
      result.append(Times(CN1, Sqrt(y1)));
      result.append(Sqrt(y2));
      result.append(Times(CN1, Sqrt(y2)));
    } else {
      result.append(Plus(sum, Sqrt(y1)));
      result.append(Plus(sum, Times(CN1, Sqrt(y1))));
      result.append(Plus(sum, Sqrt(y2)));
      result.append(Plus(sum, Times(CN1, Sqrt(y2))));
    }
    if (createSet) {
      return createSet(result);
    }
    return evalAndSort(result, sort);
  }

  /**
   * Solve the special case of a "Quasi-symmetric equation" <code>
   * Solve(a*x^4+b*x^3+c*x^2+b*x+a==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quartic_equation">Wikipedia - Quartic equation</a>. See
   * Bronstein 1.6.2.4
   *
   * @param a coefficient for <code>x^4</code> and <code>x</code>
   * @param b coefficient for <code>x^3</code> and <code>x</code>
   * @param c coefficient for <code>x^2</code>
   * @return
   */
  public static IASTAppendable quasiSymmetricQuarticSolve(IExpr a, IExpr b, IExpr c) {
    return quasiSymmetricQuarticSolve(a, b, c, true, true);
  }

  /**
   * Solve the special case of a "Quasi-symmetric equation" <code>
   * Solve(a*x^4+b*x^3+c*x^2+b*x+a==0,x)</code>. See
   * <a href="http://en.wikipedia.org/wiki/Quartic_equation">Wikipedia - Quartic equation</a>. See
   * Bronstein 1.6.2.4
   *
   * @param a coefficient for <code>x^4</code> and <code>x</code>
   * @param b coefficient for <code>x^3</code> and <code>x</code>
   * @param c coefficient for <code>x^2</code>
   * @return
   */
  public static IASTAppendable quasiSymmetricQuarticSolve(IExpr a, IExpr b, IExpr c,
      boolean createSet, boolean sort) {
    IASTAppendable result = F.ListAlloc(4);
    // Sqrt[b^2-4*a*c+8*a^2]
    IExpr sqrt =
        F.eval(Sqrt(Plus(Power(b, C2), Times(CN1, C4, a, c), Times(ZZ(8L), Power(a, C2)))));

    // (-b+sqrt)/(2*a)
    IExpr y1 = Times(Plus(Times(CN1, b), sqrt), Power(Times(C2, a), CN1));
    // -(b+sqrt)/(2*a)
    IExpr y2 = Times(CN1, Plus(b, sqrt), Power(Times(C2, a), CN1));

    // (y1+Sqrt[y1^2-4])/2
    result.append(Times(C1D2, Plus(y1, Sqrt(Plus(Power(y1, C2), Times(CN1, C4))))));
    // (y1-Sqrt[y1^2-4])/2
    result.append(Times(C1D2, Plus(y1, Times(CN1, Sqrt(Plus(Power(y1, C2), Times(CN1, C4)))))));
    // (y2+Sqrt[y2^2-4])/2
    result.append(Times(C1D2, Plus(y2, Sqrt(Plus(Power(y2, C2), Times(CN1, C4))))));
    // (y2-Sqrt[y2^2-4])/2
    result.append(Times(C1D2, Plus(y2, Times(CN1, Sqrt(Plus(Power(y2, C2), Times(CN1, C4)))))));
    if (createSet) {
      return createSet(result);
    }
    return evalAndSort(result, sort);
  }

  /**
   * Sort the arguments of a list.
   *
   * @param resultList assumed to be of type <code>List()</code>
   * @return sorted <code>resultList</code>
   */
  public static IASTMutable sortASTArguments(IASTMutable resultList) {
    if (resultList.isList()) {
      EvalEngine engine = EvalEngine.get();
      IASTAppendable result = F.ListAlloc(resultList.size());
      for (int i = 1; i < resultList.size(); i++) {
        IExpr temp = resultList.get(i);
        // if (temp.isList()) {
        temp = engine.evaluate(temp);
        if (temp.isList()) {
          EvalAttributes.sort((IASTMutable) temp);
          result.append(temp);
        } else {
          result.append(resultList.get(i));
        }
      }
      EvalAttributes.sort(result);
      return result;
    }
    return resultList;
  }
}
