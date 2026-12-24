package org.matheclipse.core.reflection.system;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.eval.AlgebraUtil;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>RootSum(f, form)</code> represents the sum of <code>form(r)</code> over all roots
 * <code>r</code> of the polynomial <code>f(r)</code>.
 *
 * <p>
 * When <code>form</code> is a rational function this evaluator reduces the sum to an explicit
 * rational function. The value is computed as a <em>trace over the roots</em> rather than by
 * building the polynomial resultant, because the resultant carries the free (external) variable
 * through modular polynomial arithmetic in the root variable, which makes Symja's general evaluator
 * blow up on non-trivial inputs.
 *
 * <p>
 * Two cases are handled:
 * <ul>
 * <li>The summand is parameter free, i.e. <code>A(r)/B(r)</code> with numeric coefficients. Then
 * <code>Sum_i A(r_i)/B(r_i) = Sum_k c_k*p_k</code>, where <code>c_k</code> are the coefficients of
 * <code>A*B^-1 mod f</code> and <code>p_k = Sum_i r_i^k</code> are the Newton power sums of the
 * roots.
 * <li>The summand is <code>A(r)/(C(r)*(v - r))</code> with a single external variable
 * <code>v</code> and <code>A</code>, <code>C</code> free of <code>v</code>. This is exactly the
 * shape produced by differentiating a <code>Log(v - r)</code> antiderivative. Using
 * <code>1/(v - r_i) == S(v, r_i)/f(v)</code> with <code>S(v, r) = (f(v) - f(r))/(v - r)</code>, the
 * external variable is kept out of the root arithmetic and only reappears in the final assembly.
 * </ul>
 */
public class RootSum extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(IAST ast, EvalEngine engine) {
    IExpr f = ast.arg1();
    IExpr form = ast.arg2();

    // Dummy variable for the roots to avoid naming collisions with the summand.
    ISymbol r = F.Dummy("r");

    // The polynomial whose roots are summed over.
    IExpr px = rootPolynomial(f, r, engine);
    if (px.isNIL()) {
      return F.NIL;
    }
    IExpr degreeExpr = engine.evaluate(F.Exponent(px, r));
    int degree = degreeExpr.toMachineInt();
    if (degree < 0) {
      return F.NIL;
    }
    if (degree == 0) {
      // A non-zero constant polynomial has no roots, so the sum is empty.
      return F.C0;
    }

    // Write the summand form(r) as a single fraction A(r)/B(r).
    IExpr summand = engine.evaluate(F.unaryAST1(form, r));
    // Over a common denominator the kernels of r, like Sqrt(9-r^2), are further variables of
    // polynomials, and the GCD of such polynomials doesn't end with inexact coefficients. The
    // summand isn't a rational function of r then and is kept as it is.
    final boolean inexactKernels = !summand.isFree(x -> x.isInexactNumber(), false)
        && !summand.isRationalFunctionShape(x -> x.isFree(r, true) || x.equals(r));
    IExpr qx = inexactKernels ? summand : engine.evaluate(F.Together(summand));
    IExpr ax;
    IExpr bx;
    Optional<IExpr[]> parts =
        inexactKernels ? Optional.empty() : AlgebraUtil.fractionalParts(qx, false);
    if (parts.isPresent()) {
      ax = engine.evaluate(F.ExpandAll(parts.get()[0]));
      bx = engine.evaluate(F.ExpandAll(parts.get()[1]));
    } else {
      ax = engine.evaluate(F.ExpandAll(qx));
      bx = F.C1;
    }
    if (!ax.isPolynomial(F.list(r)) || !bx.isPolynomial(F.list(r))) {
      if (degree <= 2) {
        // The roots of a linear or quadratic polynomial are plain radicals - and Root(f, k) itself
        // auto-expands exactly up to degree 2 (see Root#evaluate) - so the sum is written out.
        // RootSum(#^2-#+a&, Sin(#)&) evaluates to Sin(1/2*(1-Sqrt(1-4*a))) +
        // Sin(1/2*(1+Sqrt(1-4*a))). Note it returns that plain sum over
        // the roots, not a Simplify'd product form, so no simplification is applied here.
        IExpr expanded = expandOverRoots(ast, false, engine);
        if (expanded.isPresent()) {
          return expanded;
        }
      }
      Predicate<IExpr> parameter =
          x -> x.isSymbol() && !x.equals(r) && !((ISymbol) x).isConstantAttribute();
      if (!px.isFree(x -> x.isInexactNumber(), false) && px.isFree(parameter, false)
          && qx.isFree(parameter, false)) {
        // the roots of a polynomial with machine coefficients are machine numbers: the sum of
        // Exp(#)& over them is one
        IExpr numeric = numericEval(ast, engine);
        if (numeric.isPresent() && numeric.isNumber()) {
          return numeric;
        }
      }
      // A non-rational summand such as Log(x + #) cannot be reduced to a rational function of the
      // coefficients of f, so the expression stays inert - RootSum is exactly the canonical closed
      // form for the integral of a rational function (Rothstein-Trager), and expanding it into the
      // explicit roots defeats its purpose: the radicals only exist for degree <= 4, they are far
      // larger than the RootSum, and Sum_i Log(x + r_i) is not equal to Log(Product_i (x + r_i)) on
      // the principal branch anyway. Use Normal(RootSum(...)) to expand over the roots on demand.
      return evaluatedSummand(ast, form, engine);
    }

    // Variables doesn't count a kernel like E^x as a parameter, so the summand would go to the
    // parameter free algorithm below, whose extended GCD expands the kernel without end. A kernel
    // of a variable, like (1+x)^(1/10) in the derivative of a RootSum of Log((1+x)^(1/10)-#), is a
    // parameter of the coefficient algorithm, whose solve puts its powers over common denominators
    // again and again: as a symbol it is a polynomial parameter.
    IAST kernels = parameterKernels(F.List(px, qx), r, engine);
    if (kernels.argSize() > 0) {
      IExpr sum = sumWithKernelsAsSymbols(px, qx, r, kernels, engine);
      if (sum.isPresent() || !hasParameters(F.List(px, qx), r, engine)) {
        return sum;
      }
      // with a parameter which Variables sees the coefficient algorithm below takes the kernels
    }

    // the sum is linear: a factor of the summand which is free of the root variable is a factor of
    // the sum. Without it the summand may have a single parameter, which the residue algorithm
    // below sums in closed form, where the general solve over the parameters is slow.
    IExpr contentA = parameterContent(ax, r, engine);
    IExpr contentB = parameterContent(bx, r, engine);
    if (contentA.isPresent() || contentB.isPresent()) {
      IExpr numerator = contentA.isPresent() ? engine.evaluate(F.Cancel(F.Divide(ax, contentA))) : ax;
      IExpr denominator =
          contentB.isPresent() ? engine.evaluate(F.Cancel(F.Divide(bx, contentB))) : bx;
      if (numerator.isPolynomial(F.list(r)) && denominator.isPolynomial(F.list(r))) {
        IExpr sum = engine.evaluate(F.RootSum(F.Function(F.List(r), px),
            F.Function(F.List(r), F.Divide(numerator, denominator))));
        if (!sum.isAST(S.RootSum)) {
          return F.Times(contentA.orElse(F.C1), F.Power(contentB.orElse(F.C1), F.CN1), sum);
        }
        // the algorithms below get the summand with its content
      }
    }

    // Make the root polynomial monic; roots (and hence their power sums) are unchanged.
    IExpr leadingCoefficient = engine.evaluate(F.Coefficient(px, r, F.ZZ(degree)));
    IExpr pMonic = engine.evaluate(F.ExpandAll(F.Times(F.Power(leadingCoefficient, F.CN1), px)));
    IExpr[] powerSums = powerSums(pMonic, r, degree, engine);

    // Free variables of the summand other than the bound root variable r.
    IExpr singleExternal = F.NIL;
    int externalCount = 0;
    IExpr summandVars = engine.evaluate(F.Variables(qx));
    if (summandVars.isList()) {
      IAST varList = (IAST) summandVars;
      for (int i = 1; i < varList.size(); i++) {
        IExpr var = varList.get(i);
        if (!var.equals(r)) {
          externalCount++;
          singleExternal = var;
        }
      }
    }

    if (externalCount == 0) {
      // Parameter free rational summand: the sum is a rational number.
      return rootSumConstant(pMonic, ax, bx, r, powerSums, degree, engine);
    }
    if (externalCount == 1) {
      IExpr result = rootSumResidue(pMonic, ax, bx, r, singleExternal, powerSums, degree, engine);
      if (result.isPresent()) {
        return result;
      }
    }

    // Fallback for all parameter-dependent rational summands:
    // Try the general trace over roots algorithm.
    IExpr result = rootSumConstant(pMonic, ax, bx, r, powerSums, degree, engine);
    if (result.isPresent()) {
      return result;
    }

    // Keep the expression inert for forms we cannot reduce to a rational function;
    return F.NIL;
  }

  /**
   * Expand <code>RootSum(f, form)</code> into the explicit sum <code>Sum_i form(r_i)</code> over
   * the roots <code>r_i</code> of <code>f</code>.
   *
   * <p>
   * This is what <code>Normal(RootSum(f, form))</code> does. It is deliberately <em>not</em> part
   * of the automatic evaluation: a summand which reduces to a rational function is handled exactly
   * by {@link #evaluate(IAST, EvalEngine)}, and for every other summand the explicit form only
   * exists when the roots are expressible in radicals - i.e. for degree <code>&lt;= 4</code>.
   *
   * @param rootSumAST a <code>RootSum(f, form)</code> expression
   * @param engine the evaluation engine
   * @return the expanded sum, or {@link F#NIL} if the roots cannot be written explicitly
   */
  public static IExpr expandOverRoots(IAST rootSumAST, EvalEngine engine) {
    return expandOverRoots(rootSumAST, true, engine);
  }

  /**
   * The expanded polynomial <code>f(r)</code> whose roots are summed over.
   *
   * @return {@link F#NIL} if <code>f(r)</code> isn't a polynomial in <code>r</code>
   */
  private static IExpr rootPolynomial(IExpr f, ISymbol r, EvalEngine engine) {
    IExpr px = engine.evaluate(F.ExpandAll(engine.evaluate(F.unaryAST1(f, r))));
    return px.isPolynomial(F.list(r)) ? px : F.NIL;
  }

  /**
   * @param simplify if <code>true</code> try to condense the explicit sum with
   *        {@link S#FullSimplify}. The automatic degree <code>&lt;= 2</code> expansion passes
   *        <code>false</code>, because the expected answer there is the plain sum over the roots.
   * @see #expandOverRoots(IAST, EvalEngine)
   */
  public static IExpr expandOverRoots(IAST rootSumAST, boolean simplify, EvalEngine engine) {
    if (rootSumAST.argSize() != 2) {
      return F.NIL;
    }
    IExpr f = rootSumAST.arg1();
    IExpr form = rootSumAST.arg2();
    ISymbol r = F.Dummy("r");
    IExpr px = rootPolynomial(f, r, engine);
    if (px.isNIL()) {
      return F.NIL;
    }
    IExpr degreeExpr = engine.evaluate(F.Exponent(px, r));
    if (degreeExpr.toMachineInt() <= 0) {
      return F.NIL;
    }
    IASTMutable rootsAST = RootsFunctions.rootsOfExprPolynomial(px, F.List(r), false, true);
    if (rootsAST == null || !rootsAST.isPresent() || !rootsAST.isList()) {
      return F.NIL;
    }
    IASTAppendable sum = F.PlusAlloc(rootsAST.size());
    for (int i = 1; i < rootsAST.size(); i++) {
      // Together condenses a root like 1/2-Sqrt(1-4*a)/2 into 1/2*(1-Sqrt(1-4*a)). The root is
      // printed inside the summand, so this is what makes RootSum(#^2-#+a&, Sin(#)&) come out as
      // Sin(1/2*(1-Sqrt(1-4*a)))+Sin(1/2*(1+Sqrt(1-4*a))).
      IExpr root = engine.evaluate(F.Together(rootsAST.get(i)));
      sum.append(engine.evaluate(F.unaryAST1(form, root)));
    }
    IExpr summed = engine.evaluate(sum);
    if (!simplify) {
      return summed;
    }
    // FullSimplify is only cosmetic here - `summed` is already the complete explicit sum over the
    // roots. On a sum of solvable radicals (e.g. the four (-1)^(1/4) roots of x^4+1) it can recurse
    // until the Java stack overflows, so treat any failure as "leave it unsimplified" rather than
    // letting it abort the whole evaluation.
    try {
      IExpr simplified = engine.evaluate(F.FullSimplify(summed));
      if (simplified.isPresent()) {
        return simplified;
      }
    } catch (StackOverflowError soe) {
      // fall through to the un-simplified sum
    } catch (RuntimeException rex) {
      org.matheclipse.core.eval.Errors.rethrowsInterruptException(rex);
    }
    return summed;
  }

  /**
   * The roots of the polynomial <code>px</code> in <code>r</code> at the precision of the engine,
   * as the numerical values of <code>Root(f, i)</code>: the roots of
   * {@link RootsFunctions#complexRoots} have the digits of a machine number, and a sum of
   * <code>PolyGamma</code> over them had 16 correct digits of 40.
   *
   * @return <code>null</code> if a root has no numerical value
   */
  private static IAST arbitraryPrecisionRoots(IExpr f, IExpr px, ISymbol r, EvalEngine engine) {
    int degree = engine.evaluate(F.Exponent(px, r)).toIntDefault();
    // toIntDefault() returns Integer.MIN_VALUE, a negative number, for a non-integer exponent
    if (degree <= 0) {
      return null;
    }
    IASTAppendable roots = F.ListAlloc(degree);
    for (int i = 1; i <= degree; i++) {
      IExpr root = engine.evalN(F.Root(f, F.ZZ(i)), engine.getNumericPrecision());
      if (!root.isNumber()) {
        return null;
      }
      roots.append(root);
    }
    return roots;
  }

  /**
   * The machine number roots of a polynomial with a coefficient which isn't real.
   *
   * @return <code>null</code> if all coefficients are real, one has no numerical value or the roots
   *         aren't found
   */
  private static IAST nonRealPolynomialRoots(IExpr px, ISymbol r, EvalEngine engine) {
    if (!px.isPolynomial(F.list(r))) {
      return null;
    }
    IExpr list = engine.evaluate(F.CoefficientList(px, r));
    if (!list.isList() || list.argSize() < 2) {
      return null;
    }
    IExpr[] coefficients = ((IAST) list).toArray(1);
    boolean nonReal = false;
    for (IExpr coefficient : coefficients) {
      if (!coefficient.isNumericFunction(true)) {
        return null;
      }
      nonReal |= coefficient.evalfc().getImaginary() != 0.0;
    }
    IExpr[] roots = nonReal ? Root.nonRealPolynomialRoots(coefficients) : null;
    return roots == null ? null : F.List(roots);
  }

  /**
   * The derivative of <code>Sum_i form(r_i)</code> for a polynomial <code>f(r,x)</code> whose roots
   * move with <code>x</code>. From <code>f(r,x)==0</code> each one has the derivative
   * <code>-f_x/f_r</code>, so the sum has the derivative
   * <code>Sum_i form_x(r_i) - form_r(r_i)*f_x(r_i)/f_r(r_i)</code> over the same roots.
   *
   * @return {@link F#NIL} if <code>f(r)</code> isn't a polynomial in <code>r</code>
   */
  static @AllowNIL IExpr derivativeWithRoots(IExpr f, IExpr form, IExpr x, EvalEngine engine) {
    ISymbol r = F.Dummy("r");
    IExpr px = rootPolynomial(f, r, engine);
    if (px.isNIL() || px.isFree(r, true)) {
      return F.NIL;
    }
    IExpr formR = engine.evaluate(F.unaryAST1(form, r));
    IExpr body = engine.evaluate(F.Subtract(F.D(formR, x),
        F.Times(F.D(formR, r), F.D(px, x), F.Power(F.D(px, r), F.CN1))));
    if (!body.isFree(e -> e.isAST(S.D), true)) {
      return F.NIL;
    }
    return engine.evaluate(F.RootSum(f, pureFunction(body, r)));
  }

  /**
   * The pure function of the variable <code>r</code> with the value <code>body</code>: with a slot
   * for <code>r</code>, or with a named parameter if <code>body</code> has slots already, which
   * belong to an enclosing or to an inner pure function.
   */
  public static IExpr pureFunction(IExpr body, ISymbol r) {
    return body.isFree(e -> e.isAST(S.Function) || e.isAST(S.Slot) || e.isAST(S.SlotSequence), true)
        ? F.Function(F.subst(body, r, F.Slot1))
        : F.Function(F.List(r), body);
  }

  @Override
  public IExpr numericEval(final IAST ast, EvalEngine engine) {
    // Ensure the expected number of arguments are present.
    if (ast.argSize() != 2) {
      return F.NIL;
    }

    IExpr f = ast.arg1();
    IExpr form = ast.arg2();

    // 1. Create a dummy variable for the polynomial to avoid naming collisions[cite: 1].
    ISymbol r = F.Dummy("r");

    // 2. Evaluate the pure function 'f' with the dummy variable 'r' to extract the polynomial[cite:
    // 1].
    IExpr px = engine.evaluate(F.ExpandAll(engine.evaluate(F.unaryAST1(f, r))));
    // if (!px.isPolynomial(F.list(r))) {
    // return F.NIL;
    // }

    // 3. Delegate to RootsFunctions to find the complex roots of the evaluated polynomial[cite: 3].
    // RootsFunctions.complexRoots expects an IAST of variables (size 2, representing List[r])[cite:
    // 3].
    IAST variables = F.List(r);
    IAST rootsList = engine.isArbitraryMode() ? arbitraryPrecisionRoots(f, px, r, engine)
        : nonRealPolynomialRoots(px, r, engine);
    if (rootsList == null && !engine.isArbitraryMode()) {
      rootsList = RootsFunctions.complexRoots(px, variables, engine);
    }

    // 4. Verify that the root finding was successful and returned a list[cite: 3].
    if (rootsList == null || !rootsList.isList()) {
      return F.NIL;
    }

    // 5. Accumulate the sum of form(root) for each discovered numerical root[cite: 1].
    IASTAppendable sum = F.PlusAlloc(rootsList.size());
    for (int i = 1; i < rootsList.size(); i++) {
      IExpr rootValue = rootsList.get(i);

      // Apply the summand 'form' function to the current root value[cite: 1].
      IExpr summand = engine.evaluate(F.unaryAST1(form, rootValue));
      sum.append(summand);
    }

    // 6. Return the fully evaluated numerical sum[cite: 1].
    return engine.evaluate(sum);
  }

  /**
   * Newton power sums <code>p_k = Sum_i r_i^k</code>, for <code>k = 0..degree-1</code>, of the
   * roots of the monic polynomial <code>pMonic</code>.
   */
  private static IExpr[] powerSums(IExpr pMonic, ISymbol r, int degree, EvalEngine engine) {
    // coefficient[j] is the coefficient of r^j, for j < degree (the coefficient of r^degree is 1).
    IExpr[] coefficient = new IExpr[degree];
    for (int j = 0; j < degree; j++) {
      coefficient[j] = engine.evaluate(F.Coefficient(pMonic, r, F.ZZ(j)));
    }
    IExpr[] p = new IExpr[degree];
    p[0] = F.ZZ(degree);
    for (int k = 1; k < degree; k++) {
      // Newton's identity: p_k = -( k*a_{d-k} + Sum_{i=1}^{k-1} a_{d-i}*p_{k-i} ).
      IASTAppendable sum = F.PlusAlloc(k + 1);
      sum.append(F.Times(F.ZZ(k), coefficient[degree - k]));
      for (int i = 1; i <= k - 1; i++) {
        sum.append(F.Times(coefficient[degree - i], p[k - i]));
      }
      p[k] = engine.evaluate(F.Negate(sum));
    }
    return p;
  }

  /**
   * <code>Sum_i h(r_i)</code> over the roots of <code>pMonic</code>, where <code>h</code> is a
   * polynomial in <code>r</code> whose coefficients are free of the external variable. Uses
   * <code>Sum_i h(r_i) = Sum_k coefficient_k(h mod pMonic)*p_k</code>.
   */
  private static IExpr traceOverRoots(IExpr h, IExpr pMonic, ISymbol r, IExpr[] powerSums,
      int degree, EvalEngine engine) {
    IExpr reduced = engine.evaluate(F.PolynomialRemainder(h, pMonic, r));
    IExpr[] coefficients = new IExpr[degree];
    for (int k = 0; k < degree; k++) {
      coefficients[k] = engine.evaluate(F.Coefficient(reduced, r, F.ZZ(k)));
    }
    return trace(coefficients, powerSums, degree, engine);
  }

  /**
   * <code>Sum_k coefficient_k*p_k</code> for a polynomial <code>Sum_k coefficient_k*r^k</code> of
   * degree less than <code>degree</code> which is already reduced modulo the root polynomial.
   *
   * @see #traceOverRoots(IExpr, IExpr, ISymbol, IExpr[], int, EvalEngine)
   */
  private static IExpr trace(IExpr[] coefficients, IExpr[] powerSums, int degree,
      EvalEngine engine) {
    IASTAppendable sum = F.PlusAlloc(degree);
    for (int k = 0; k < degree; k++) {
      if (!coefficients[k].isZero()) {
        sum.append(F.Times(coefficients[k], powerSums[k]));
      }
    }
    return engine.evaluate(sum);
  }

  /**
   * The modular inverse <code>b(r)^-1 mod pMonic(r)</code>, or {@link F#NIL} if <code>b</code> and
   * <code>pMonic</code> are not coprime (i.e. a root of the denominator is a root of the
   * polynomial).
   */
  private static IExpr modularInverse(IExpr b, IExpr pMonic, ISymbol r, EvalEngine engine) {
    if (b.isFree(r)) {
      // b is a unit (constant) with respect to r.
      return b.isZero() ? S.ComplexInfinity : engine.evaluate(F.Power(b, F.CN1));
    }
    IExpr extendedGCD = S.PolynomialExtendedGCD.of(engine, b, pMonic, r);
    if (!extendedGCD.isList() || extendedGCD.size() != 3) {
      return F.NIL; // Evaluation failure
    }
    IExpr gcd = ((IAST) extendedGCD).arg1();
    IExpr cofactors = ((IAST) extendedGCD).arg2();
    if (!gcd.isFree(r) || gcd.isZero() || !cofactors.isList() || cofactors.size() < 2) {
      // A gcd depending on r has positive degree, so b is not invertible modulo pMonic.
      return S.ComplexInfinity; // Pole indicator
    }
    IExpr s = ((IAST) cofactors).arg1(); // s*b + t*pMonic == gcd
    return engine.evaluate(F.Cancel(F.Divide(s, gcd)));
  }

  /**
   * The kernels of the polynomials in <code>expr</code> which are free of the root variable and
   * are neither symbols nor numeric, like <code>E^x</code> in the summand
   * <code>E^x/(E^x-#)&amp;</code>: the factors of sums, products and integer powers which are
   * none of these themselves.
   */
  private static IAST parameterKernels(IExpr expr, ISymbol r, EvalEngine engine) {
    Set<IExpr> kernels = new LinkedHashSet<IExpr>();
    collectKernels(expr, r, kernels);
    IASTAppendable list = F.ListAlloc(kernels.size());
    kernels.forEach(list::append);
    return list;
  }

  private static void collectKernels(IExpr expr, ISymbol r, Set<IExpr> kernels) {
    if (!expr.isAST()) {
      return;
    }
    if (expr.isList() || expr.isPlus() || expr.isTimes()
        || (expr.isPower() && expr.exponent().isInteger())) {
      ((IAST) expr).forEach(x -> collectKernels(x, r, kernels));
      return;
    }
    if (expr.isFree(r) && !expr.isNumericFunction(true)) {
      kernels.add(expr);
    }
  }

  /**
   * The sum with every kernel of <code>kernels</code> replaced by a new symbol. For the root
   * arithmetic a kernel like <code>E^x</code> is a parameter as a symbol is, but the polynomial
   * algorithms would take its whole structure apart: the extended GCD of the summand's
   * denominator with the root polynomial expanded the coefficients of <code>E^x</code> without
   * end. The kernels are put back into the sum afterwards.
   *
   * @return <code>F.NIL</code> if the sum with the symbols stays unevaluated
   */
  private static @AllowNIL IExpr sumWithKernelsAsSymbols(IExpr px, IExpr qx, ISymbol r,
      IAST kernels, EvalEngine engine) {
    IASTAppendable toSymbols = F.ListAlloc(kernels.argSize());
    IASTAppendable back = F.ListAlloc(kernels.argSize());
    for (int i = 1; i < kernels.size(); i++) {
      ISymbol k = F.Dummy("k" + i);
      toSymbols.append(F.Rule(kernels.get(i), k));
      back.append(F.Rule(k, kernels.get(i)));
    }
    // the evaluated polynomial, not the held body of the function: Exp(x) in it is E^x only here
    IExpr polynomial = px.replaceAll(toSymbols).orElse(px);
    IExpr body = qx.replaceAll(toSymbols).orElse(qx);
    if (!polynomial.isFree(x -> kernels.contains(x), true)
        || !body.isFree(x -> kernels.contains(x), true)) {
      // a kernel which is left would be found again by the inner sum
      return F.NIL;
    }
    IExpr sum = engine.evaluate(
        F.RootSum(F.Function(F.List(r), polynomial), F.Function(F.List(r), body)));
    if (sum.isAST(S.RootSum)) {
      return F.NIL;
    }
    return engine.evaluate(sum.replaceAll(back).orElse(sum));
  }

  /**
   * The derivative of <code>RootSum(f, form)</code> for a summand which depends on <code>x</code>
   * only through one kernel <code>t(x)</code>, like <code>Log((1+x^6)^(1/11)-#)</code>: the sum of
   * the derivatives with respect to <code>t</code>, a rational function of <code>t</code> for a sum
   * of logarithms, times <code>t'(x)</code>. Differentiated with respect to <code>x</code> the
   * summand has powers of <code>1+x^6</code>, of its root and of <code>x</code>, which are put over
   * common denominators as independent quantities and don't cancel any more.
   *
   * @param f the polynomial function
   * @param formR the evaluated summand at the root <code>r</code>
   * @param r the root variable
   * @param x the variable of the derivative
   * @return {@link F#NIL} if the summand isn't a function of one kernel
   */
  static @AllowNIL IExpr derivativeInKernel(IExpr f, IExpr formR, ISymbol r, IExpr x,
      EvalEngine engine) {
    Set<IExpr> kernels = new LinkedHashSet<IExpr>();
    if (!collectKernelsOf(formR, r, x, kernels) || kernels.isEmpty()) {
      return F.NIL;
    }
    IExpr base = F.NIL;
    IInteger denominator = F.C1;
    if (kernels.size() > 1) {
      // powers (1+x)^(1/5) and (1+x)^(2/5) are powers of one root
      for (IExpr kernel : kernels) {
        if (!kernel.isPower() || !kernel.exponent().isRational()
            || (base.isPresent() && !base.equals(kernel.base()))) {
          return F.NIL;
        }
        base = kernel.base();
        denominator = denominator.lcm(((IRational) kernel.exponent()).denominator());
      }
    }
    final IExpr kernel =
        base.isPresent() ? F.Power(base, F.QQ(F.C1, denominator)) : kernels.iterator().next();
    final IExpr radicand = base;
    final IInteger index = denominator;
    final ISymbol t = F.Dummy("t");
    IExpr inKernel = F.subst(formR, e -> {
      if (!kernels.contains(e)) {
        if (kernel.isPlus() && e.isPlus() && !e.isFree(r, true)
            && summandsFreeOf((IAST) e, r, x).equals(kernel)) {
          return ((IAST) e).removeIf(term -> term.isFree(r, true) && !term.isFree(x, true))
              .appendClone(t);
        }
        return F.NIL;
      }
      return radicand.isPresent() ? F.Power(t, ((IRational) e.exponent()).multiply(index)) : t;
    });
    if (!inKernel.isFree(x, true)) {
      return F.NIL;
    }
    IExpr sum = engine
        .evaluate(F.RootSum(f, F.Function(r, engine.evaluate(F.D(engine.evaluate(inKernel), t)))));
    return engine.evaluate(F.Times(F.D(kernel, x), F.subst(sum, t, kernel)));
  }

  /** The sum of the terms of <code>plus</code> with <code>x</code> and without <code>r</code>. */
  private static IAST summandsFreeOf(IAST plus, ISymbol r, IExpr x) {
    IASTAppendable sum = F.PlusAlloc(plus.argSize());
    for (IExpr term : plus) {
      if (term.isFree(r, true) && !term.isFree(x, true)) {
        sum.append(term);
      }
    }
    return sum;
  }

  /**
   * Collect the largest subexpressions of <code>expr</code> with <code>x</code> and without the root
   * variable <code>r</code>, which aren't sums, products or integer powers.
   *
   * @return <code>false</code> if <code>x</code> occurs outside of such a kernel
   */
  private static boolean collectKernelsOf(IExpr expr, ISymbol r, IExpr x, Set<IExpr> kernels) {
    if (expr.equals(x)) {
      return false;
    }
    if (expr.isFree(x, true)) {
      return true;
    }
    if (!expr.isAST()) {
      return false;
    }
    if (expr.isPlus() && !expr.isFree(r, true)) {
      IAST free = summandsFreeOf((IAST) expr, r, x);
      if (free.argSize() > 1) {
        // x+Sqrt(x^2+1)-r is a function of x+Sqrt(x^2+1)
        kernels.add(free);
        return ((IAST) expr).forAll(e -> e.isFree(r, true) || collectKernelsOf(e, r, x, kernels));
      }
    }
    if (expr.isPlus() || expr.isTimes() || (expr.isPower() && expr.exponent().isInteger())
        || !expr.isFree(r, true)) {
      return ((IAST) expr).forAll(e -> collectKernelsOf(e, r, x, kernels));
    }
    kernels.add(expr);
    return true;
  }

  /**
   * The {@code RootSum} with the arithmetic in its summand function evaluated: a substitution into
   * the held body of {@code Log((2+1*x^1)^(1/14)-#1)&} leaves the term {@code (2+1*x^1)^(1/14)},
   * which evaluates to {@code (2+x)^(1/14)}. Only sums, products and powers free of the slot are
   * evaluated: a function of the slot, like {@code Length(#1)}, has its value at each root only.
   *
   * @return {@link F#NIL} if there is no such term to evaluate
   */
  private static @AllowNIL IExpr evaluatedSummand(IAST ast, IExpr form, EvalEngine engine) {
    if (!form.isFunction() || form.argSize() != 1) {
      return F.NIL;
    }
    IExpr held = form.first();
    IExpr body = F.subst(held, e -> {
      if (e.isAST() && (e.isPlus() || e.isTimes() || e.isPower()) && isArithmetic(e)) {
        IExpr value = engine.evalQuiet(e);
        return value.equals(e) ? F.NIL : value;
      }
      return F.NIL;
    });
    if (body.equals(held)) {
      return F.NIL;
    }
    return F.RootSum(ast.arg1(), F.Function(body));
  }

  /** Whether every subexpression of <code>expr</code> is an atom, a sum, a product or a power. */
  private static boolean isArithmetic(IExpr expr) {
    return !expr.has(e -> e.isAST() && !e.isPlus() && !e.isTimes() && !e.isPower(), false);
  }

  /**
   * The greatest common divisor of the coefficients of the polynomial <code>poly</code> in
   * <code>r</code>, if it has a parameter: <code>k</code> of <code>4*k+3*k*r</code>.
   *
   * @return {@link F#NIL} if the content is a number
   */
  private static @AllowNIL IExpr parameterContent(IExpr poly, ISymbol r, EvalEngine engine) {
    if (poly.isFree(r) || poly.isNumber()) {
      return F.NIL;
    }
    IExpr coefficients = engine.evaluate(F.CoefficientList(poly, r));
    if (!coefficients.isList() || coefficients.argSize() < 2) {
      return F.NIL;
    }
    IASTAppendable gcd = F.ast(S.PolynomialGCD, coefficients.argSize());
    for (IExpr coefficient : (IAST) coefficients) {
      if (!coefficient.isZero()) {
        gcd.append(coefficient);
      }
    }
    IExpr content = gcd.argSize() == 1 ? gcd.arg1() : engine.evaluate(gcd);
    if (content.isNumber() || content.isAST(S.PolynomialGCD)
        || content.isFree(x -> x.isSymbol() && !((ISymbol) x).isConstantAttribute(), true)) {
      return F.NIL;
    }
    return content;
  }

  /**
   * <code>true</code> if <code>expr</code> contains a symbol other than the bound root variable
   * <code>r</code>, i.e. if its coefficients carry free parameters.
   */
  private static boolean hasParameters(IExpr expr, ISymbol r, EvalEngine engine) {
    IExpr variables = engine.evaluate(F.Variables(expr));
    if (variables.isList()) {
      IAST variableList = (IAST) variables;
      for (int i = 1; i < variableList.size(); i++) {
        if (!variableList.get(i).equals(r)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * The coefficients <code>h_0, ..., h_(degree-1)</code> of the polynomial <code>h(r)</code> with
   * <code>h(r)*b(r) == a(r) (mod pMonic(r))</code>, i.e. of the summand <code>a/b</code> rewritten
   * as a polynomial in the root variable.
   *
   * <p>
   * They are found by solving a linear system in the basis <code>1, r, ..., r^(degree-1)</code>
   * instead of by running the extended Euclidean algorithm: {@link S#PolynomialExtendedGCD} does
   * not evaluate as soon as the coefficients contain free symbols -
   * <code>PolynomialExtendedGCD(r^3-2*r+c, r^5-a*r+b, r)</code> stays unevaluated - while the
   * multiplication matrix of <code>b</code> modulo <code>pMonic</code> needs nothing but polynomial
   * arithmetic and one solve over the field of rational functions in the parameters.
   *
   * <p>
   * The coefficients are returned instead of the assembled polynomial <code>h</code> because for a
   * parametrized polynomial each of them is already a large quotient of multivariate polynomials;
   * reading them back off <code>h</code> with {@link S#Coefficient} would put them over a common
   * denominator first and blow past {@code Config.MAX_AST_SIZE}.
   *
   * @return <code>null</code> if the system has no unique solution, which is exactly the case where
   *         <code>b</code> and <code>pMonic</code> are not coprime
   */
  private static IExpr[] modularQuotientCoefficients(IExpr ax, IExpr bx, IExpr pMonic, ISymbol r,
      int degree, EvalEngine engine) {
    // matrix[k][j] is the coefficient of r^k in b(r)*r^j reduced modulo pMonic, so that column j
    // is the image of the basis element r^j under multiplication by b.
    IExpr[][] matrix = new IExpr[degree][degree];
    for (int j = 0; j < degree; j++) {
      IExpr reduced = engine
          .evaluate(F.PolynomialRemainder(F.Expand(F.Times(bx, F.Power(r, F.ZZ(j)))), pMonic, r));
      for (int k = 0; k < degree; k++) {
        matrix[k][j] = engine.evaluate(F.Coefficient(reduced, r, F.ZZ(k)));
      }
    }
    IASTAppendable rows = F.ListAlloc(degree);
    for (int k = 0; k < degree; k++) {
      IASTAppendable row = F.ListAlloc(degree);
      for (int j = 0; j < degree; j++) {
        row.append(matrix[k][j]);
      }
      rows.append(row);
    }

    IExpr aReduced = engine.evaluate(F.PolynomialRemainder(ax, pMonic, r));
    IASTAppendable rightHandSide = F.ListAlloc(degree);
    for (int k = 0; k < degree; k++) {
      rightHandSide.append(engine.evaluate(F.Coefficient(aReduced, r, F.ZZ(k))));
    }

    IExpr solution = engine.evaluate(F.LinearSolve(rows, rightHandSide));
    if (!solution.isList() || solution.size() != degree + 1) {
      return null;
    }
    IAST solutionList = (IAST) solution;
    IExpr[] coefficients = new IExpr[degree];
    for (int j = 0; j < degree; j++) {
      coefficients[j] = solutionList.get(j + 1);
    }
    return coefficients;
  }

  /**
   * Evaluate <code>Sum_i A(r_i)/B(r_i)</code> for a summand whose coefficients are free of any
   * external variable. The result is a rational number.
   */
  private static IExpr rootSumConstant(IExpr pMonic, IExpr ax, IExpr bx, ISymbol r,
      IExpr[] powerSums, int degree, EvalEngine engine) {
    IExpr h;
    if (bx.isFree(r)) {
      if (bx.isZero()) {
        return S.ComplexInfinity;
      }
      h = engine.evaluate(F.Divide(ax, bx));
    } else {
      if (hasParameters(pMonic, r, engine) || hasParameters(ax, r, engine)
          || hasParameters(bx, r, engine)) {
        // Over a parametrized coefficient domain B^-1 mod pMonic is a quotient of multivariate
        // polynomials; multiplying it by A and reducing the product modulo pMonic again exceeds
        // Config.MAX_AST_SIZE long before anything cancels. Solve for the coefficients of
        // A*B^-1 mod pMonic in one step instead.
        IExpr[] coefficients = modularQuotientCoefficients(ax, bx, pMonic, r, degree, engine);
        if (coefficients != null) {
          return engine.evaluate(F.Together(trace(coefficients, powerSums, degree, engine)));
        }
      }
      IExpr inverse = modularInverse(bx, pMonic, r, engine);
      if (inverse.isNIL()) {
        // PolynomialExtendedGCD failed to evaluate symbolically.
        return F.NIL;
      }
      if (inverse == S.ComplexInfinity) {
        // A root of the denominator coincides with a root of the polynomial: pole.
        return S.ComplexInfinity;
      }
      h = engine.evaluate(F.Times(ax, inverse));
    }
    return engine.evaluate(F.Together(traceOverRoots(h, pMonic, r, powerSums, degree, engine)));
  }

  /**
   * Evaluate <code>Sum_i A(r_i)/(C(r_i)*(v - r_i))</code> for a summand whose denominator contains
   * the linear factor <code>(v - r)</code> in the single external variable <code>v</code>. Returns
   * {@link F#NIL} when the summand does not have this shape.
   */
  private static IExpr rootSumResidue(IExpr pMonic, IExpr ax, IExpr bx, ISymbol r, IExpr v,
      IExpr[] powerSums, int degree, EvalEngine engine) {
    // Split off the (v - r) factor of the denominator.
    IExpr quotientRemainder =
        engine.evaluate(F.PolynomialQuotientRemainder(bx, F.Subtract(v, r), r));
    if (!quotientRemainder.isList() || quotientRemainder.size() != 3) {
      return F.NIL;
    }
    IExpr remainder = ((IAST) quotientRemainder).arg2();
    if (!remainder.isZero()) {
      return F.NIL;
    }
    IExpr cx = ((IAST) quotientRemainder).arg1(); // bx == cx*(v - r)
    if (!cx.isFree(v) || !ax.isFree(v)) {
      return F.NIL;
    }

    // Invert C(r) modulo pMonic(r); this arithmetic is free of the external variable.
    IExpr cInverse = modularInverse(cx, pMonic, r, engine);
    if (cInverse.isNIL()) {
      return F.NIL;
    }
    IExpr aHat = engine.evaluate(F.PolynomialRemainder(F.Times(ax, cInverse), pMonic, r));

    // S(v, r) = (pMonic(v) - pMonic(r))/(v - r); at a root r_i this gives 1/(v - r_i) ==
    // S/pMonic(v).
    IExpr pv = engine.evaluate(F.subst(pMonic, e -> e.equals(r) ? v : F.NIL));
    IExpr sVR = engine.evaluate(F.Cancel(F.Divide(F.Subtract(pv, pMonic), F.Subtract(v, r))));

    // numerator = Sum_m T_m*v^m with T_m = trace(aHat*s_m), s_m = Coefficient(S, v, m).
    IASTAppendable numerator = F.PlusAlloc(degree);
    for (int m = 0; m < degree; m++) {
      IExpr sm = engine.evaluate(F.Coefficient(sVR, v, F.ZZ(m)));
      if (sm.isZero()) {
        continue;
      }
      IExpr tm =
          traceOverRoots(engine.evaluate(F.Times(aHat, sm)), pMonic, r, powerSums, degree, engine);
      if (!tm.isZero()) {
        numerator.append(F.Times(tm, F.Power(v, F.ZZ(m))));
      }
    }
    return engine.evaluate(F.Together(F.Divide(numerator, pv)));
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_2;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }
}
