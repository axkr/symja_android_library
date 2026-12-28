package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IRational;

/**
 * The solutions of <code>a*Sin(A) - a*Sin(B) == 0</code> or <code>a*Cos(A) - a*Cos(B) == 0</code>
 * with <code>A</code>, <code>B</code> linear in the variable: <code>A - B == 2*Pi*C(k)</code> or
 * <code>A + B == Pi + 2*Pi*C(k)</code> (<code>A + B == 2*Pi*C(k)</code> for <code>Cos</code>).
 * <code>Sin(A) == Cos(B)</code> is <code>Sin(A) == Sin(Pi/2 - B)</code>. Each equation is linear in
 * the variable; one in which the variable cancels holds for every value or for none.
 * <code>Tan(A) == Tan(B)</code> and <code>Cot(A) == Cot(B)</code> are <code>A - B == Pi*C(k)</code>
 * without the poles. For {@link #ofQuadratic} the arguments may have the degree 2 as well.
 */
public final class TrigEqualFamilies {

  /** The integer parameter <code>C(k)</code> of the families. */
  public final IAST parameter;

  /** The values of the variable, each a family in {@link #parameter}. */
  public final List<IExpr> roots;

  /** Whether the equation holds for every value of the variable. */
  public final boolean everyValue;

  /** The families without the member for <code>C(k) == 0</code>, which is a pole. */
  private final List<IExpr> withoutZero;

  private TrigEqualFamilies(IAST parameter, List<IExpr> roots, boolean everyValue) {
    this(parameter, roots, everyValue, List.of());
  }

  private TrigEqualFamilies(IAST parameter, List<IExpr> roots, boolean everyValue,
      List<IExpr> withoutZero) {
    this.parameter = parameter;
    this.roots = roots;
    this.everyValue = everyValue;
    this.withoutZero = withoutZero;
  }

  /** The condition of the parameter for a family of {@link #roots}. */
  public IExpr condition(IExpr root) {
    final IExpr integer = F.Element(parameter, S.Integers);
    return withoutZero.contains(root) ? F.And(integer, F.Unequal(parameter, F.C0)) : integer;
  }

  /**
   * The families of solutions of <code>f == 0</code>.
   *
   * @return <code>null</code> if <code>f</code> isn't a difference of two such terms, or if it
   *         can't be decided whether an equation without the variable holds
   */
  public static TrigEqualFamilies of(IExpr f, IExpr variable, EvalEngine engine) {
    return of(f, variable, 1, engine);
  }

  /**
   * The same as {@link #of(IExpr, IExpr, EvalEngine)} for arguments <code>A</code>, <code>B</code>
   * of degree 1 or 2 in the variable. The roots of a quadratic equation are complex for some values
   * of {@link #parameter}.
   */
  public static TrigEqualFamilies ofQuadratic(IExpr f, IExpr variable, EvalEngine engine) {
    return of(f, variable, 2, engine);
  }

  private static TrigEqualFamilies of(IExpr f, IExpr variable, int degree, EvalEngine engine) {
    if (!f.isPlus() || f.argSize() != 2) {
      return null;
    }
    IExpr[] first = trigTerm(f.first(), variable, degree, engine);
    IExpr[] second = trigTerm(f.second(), variable, degree, engine);
    if (first == null || second == null
        || !engine.evaluate(F.Plus(first[0], second[0])).isZero()) {
      return null;
    }
    IExpr a = first[2];
    IExpr b = second[2];
    if (isTanOrCot(first[1]) || isTanOrCot(second[1])) {
      return first[1] == second[1] ? equalTangents(first[1], a, b, variable, engine) : null;
    }
    boolean sin = first[1] == S.Sin;
    if (first[1] != second[1]) {
      // the Cos term as a Sin term
      if (first[1] == S.Cos) {
        a = F.Subtract(F.CPiHalf, a);
      } else {
        b = F.Subtract(F.CPiHalf, b);
      }
      sin = true;
    }
    IAST k = F.C(engine.incConstantCounter());
    IExpr period = F.Times(F.C2Pi, k);
    IExpr[][] families = {{F.Subtract(a, b), period},
        {F.Plus(a, b), sin ? F.Plus(S.Pi, period) : period}};
    List<IExpr> roots = new ArrayList<IExpr>(2);
    for (IExpr[] family : families) {
      final IExpr argument = engine.evaluate(F.Expand(family[0]));
      IExpr[] linear = argument.linear(variable);
      if (linear == null) {
        if (degree < 2 || !appendQuadraticRoots(argument, family[1], variable, roots, engine)) {
          return null;
        }
        continue;
      }
      if (linear[1].isZero()) {
        // the variable cancels: the family holds for every value or for none
        IExpr turns = engine.evaluate(
            F.Divide(F.Subtract(linear[0], F.Subtract(family[1], period)), F.C2Pi));
        if (turns.isInteger()) {
          return new TrigEqualFamilies(k, roots, true);
        }
        double value = turns.isNumericFunction() ? turns.evalf() : Double.NaN;
        if (Double.isNaN(value) || Math.abs(value - Math.rint(value)) < 1.0e-10) {
          // a symbolic offset, or one which can't be told from a whole number of turns
          return null;
        }
        continue;
      }
      IExpr root =
          engine.evaluate(F.Expand(F.Divide(F.Subtract(family[1], linear[0]), linear[1])));
      IExpr[] inK = root.linear(k);
      if (inK != null && inK[1].isNegative()) {
        // C(k) runs over all integers, so -C(k) is written as C(k)
        root = engine.evaluate(F.Subtract(inK[0], F.Times(inK[1], k)));
      }
      roots.add(root);
    }
    return new TrigEqualFamilies(k, roots, false);
  }

  private static boolean isTanOrCot(IExpr head) {
    return head == S.Tan || head == S.Cot;
  }

  /** Append both roots of <code>argument == value</code> for a quadratic <code>argument</code>. */
  private static boolean appendQuadraticRoots(IExpr argument, IExpr value, IExpr variable,
      List<IExpr> roots, EvalEngine engine) {
    final IExpr list = engine.evaluate(F.CoefficientList(F.Subtract(argument, value), variable));
    if (!list.isList3()) {
      return false;
    }
    final IExpr c = ((IAST) list).arg1();
    final IExpr b = ((IAST) list).arg2();
    final IExpr a = ((IAST) list).arg3();
    final IExpr twoA = F.Times(F.C2, a);
    final IExpr root =
        F.Sqrt(engine.evaluate(F.Expand(F.Subtract(F.Sqr(b), F.Times(F.C4, a, c)))));
    roots.add(engine.evaluate(F.Divide(F.Subtract(F.Negate(b), root), twoA)));
    roots.add(engine.evaluate(F.Divide(F.Plus(F.Negate(b), root), twoA)));
    return true;
  }

  /** The largest number of families into which the poles of a tangent split the solutions. */
  private static final int MAX_TANGENT_FAMILIES = 12;

  /**
   * <code>Tan(a) == Tan(b)</code> or <code>Cot(a) == Cot(b)</code> for arguments with rational
   * coefficients: <code>a - b == Pi*C(k)</code> without the values for which both sides have a pole.
   */
  private static TrigEqualFamilies equalTangents(IExpr head, IExpr a, IExpr b, IExpr variable,
      EvalEngine engine) {
    final IExpr difference = engine.evaluate(F.Expand(F.Subtract(a, b)));
    for (IExpr argument : new IExpr[] {a, b}) {
      final IExpr list = engine.evaluate(F.CoefficientList(argument, variable));
      if (!list.isList() || !((IAST) list).forAll(IExpr::isRational)) {
        return null;
      }
    }
    final IExpr[] linearA = a.linear(variable);
    final IExpr[] linearB = b.linear(variable);
    final IExpr[] linear = difference.linear(variable);
    final List<IExpr> roots = new ArrayList<IExpr>(2);
    if (linear == null) {
      if (linearA == null && linearB == null) {
        return null;
      }
      final IAST k = F.C(engine.incConstantCounter());
      if (!appendQuadraticRoots(difference, F.Times(S.Pi, k), variable, roots, engine)) {
        return null;
      }
      // a pole for another value than 0 of the linear argument would make Pi the root of a
      // polynomial with rational coefficients; Cot has a pole where both arguments are 0
      final List<IExpr> poles = new ArrayList<IExpr>(2);
      if (head == S.Cot) {
        final IExpr[] argument = linearA != null ? linearA : linearB;
        final IExpr zero = engine.evaluate(F.Negate(F.Divide(argument[0], argument[1])));
        for (IExpr root : roots) {
          if (engine.evaluate(F.subst(root, x -> x.equals(k) ? F.C0 : F.NIL)).equals(zero)
              && engine.evaluate(F.subst(difference, variable, zero)).isZero()) {
            poles.add(root);
          }
        }
      }
      return new TrigEqualFamilies(k, roots, false, poles);
    }
    if (linearA == null || linear[1].isZero()) {
      return null;
    }
    // a == Pi*k*p/q + offset for the k-th solution
    final IRational slope = (IRational) engine.evaluate(F.Divide(linearA[1], linear[1]));
    final IExpr offset =
        engine.evaluate(F.Subtract(linearA[0], F.Times(slope, linear[0])));
    final int q = slope.denominator().toIntDefault();
    if (q < 0) {
      return null;
    }
    int modulus = 1;
    int pole = -1;
    if (offset.isZero()) {
      if (head == S.Cot) {
        modulus = q;
        pole = 0;
      } else if ((q & 1) == 0) {
        modulus = q;
        pole = q / 2;
      }
      if (modulus > MAX_TANGENT_FAMILIES) {
        return null;
      }
    }
    final IAST k = F.C(engine.incConstantCounter());
    for (int i = 0; i < modulus; i++) {
      if (i != pole) {
        final IExpr turns = F.Plus(F.ZZ(i), F.Times(F.ZZ(modulus), k));
        IExpr root = engine.evaluate(
            F.Expand(F.Divide(F.Subtract(F.Times(S.Pi, turns), linear[0]), linear[1])));
        final IExpr[] inK = root.linear(k);
        if (inK != null && inK[1].isNegativeResult()) {
          root = engine.evaluate(F.Subtract(inK[0], F.Times(inK[1], k)));
        }
        roots.add(root);
      }
    }
    return new TrigEqualFamilies(k, roots, false);
  }

  /**
   * <code>{amplitude, head, argument}</code> of a term <code>amplitude*f(argument)</code> for
   * <code>Sin, Cos, Tan, Cot</code> with an amplitude free of the variable and an argument which is
   * a polynomial of at most the given degree in it.
   *
   * @return <code>null</code> if the term isn't of that form
   */
  private static IExpr[] trigTerm(IExpr term, IExpr variable, int degree, EvalEngine engine) {
    IExpr amplitude = F.C1;
    IExpr function = term;
    if (term.isTimes()) {
      IAST times = (IAST) term;
      int position = times.indexOf(x -> !x.isFree(variable));
      if (position < 0 || times.exists(x -> !x.isFree(variable), position + 1)) {
        return null;
      }
      function = times.get(position);
      amplitude = times.removeAtCopy(position).oneIdentity1();
    }
    if (!(function.isAST(S.Sin, 2) || function.isAST(S.Cos, 2) || function.isAST(S.Tan, 2)
        || function.isAST(S.Cot, 2))) {
      return null;
    }
    IExpr[] linear = function.first().linear(variable);
    if (linear == null) {
      if (degree < 2 || !function.first().isPolynomial(variable)
          || !engine.evaluate(F.Exponent(function.first(), variable)).equals(F.C2)) {
        return null;
      }
    } else if (linear[1].isZero()) {
      return null;
    }
    return new IExpr[] {amplitude, function.head(), function.first()};
  }
}
