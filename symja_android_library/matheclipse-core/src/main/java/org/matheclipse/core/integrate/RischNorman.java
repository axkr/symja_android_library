package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Heuristic Risch-Norman ("parallel Risch") integration.
 *
 * <p>
 * The integrand is rewritten as a rational function of the integration variable <code>x</code> and
 * a set of transcendental kernels <code>&theta;<sub>j</sub></code> (<code>Exp</code>,
 * <code>Log</code>, <code>Tan</code>, <code>Tanh</code>, <code>Sin/Cos</code>,
 * <code>Sinh/Cosh</code>) whose derivatives are again rational in <code>x</code> and the kernels.
 * An ansatz
 *
 * <pre>
 * F = (sum of c_i * monomial_i) / D + sum of b_j * Log(L_j)
 * </pre>
 *
 * with undetermined coefficients is differentiated and the resulting linear system for
 * <code>c_i, b_j</code> is solved. If the system is inconsistent the method fails fast and returns
 * {@link F#NIL} so that the caller can fall back to the Rubi rules.
 *
 * <p>
 * See: K. Geddes, L. Stefanus: "On the Risch-Norman integration method and its implementation in
 * MAPLE".
 */
public class RischNorman {

  /** Maximum number of transcendental kernels. */
  private static final int MAX_KERNELS = 4;

  /** Maximum number of undetermined coefficients in the ansatz. */
  private static final int MAX_UNKNOWNS = 150;

  /** The size of an integrand whose terms are grouped by their exponentials. */
  private static final int MAX_GROUPING_LEAVES = 1500;

  /** Recursion guard. */
  private static final ThreadLocal<Boolean> ACTIVE = ThreadLocal.withInitial(() -> Boolean.FALSE);

  /** Set while a stage re-enters Integrate on rewritten pieces of an integrand. */
  private static final ThreadLocal<Boolean> RADICAL_TOWER_OFF =
      ThreadLocal.withInitial(() -> Boolean.FALSE);

  /**
   * Run a stage which re-enters Integrate on rewritten pieces of the integrand without the radical
   * tower stage: that stage has already been tried on the whole integrand, and the pieces are no
   * easier for it, only more numerous.
   */
  public static IExpr withoutRadicalTower(java.util.function.Supplier<IExpr> stage) {
    boolean old = RADICAL_TOWER_OFF.get().booleanValue();
    RADICAL_TOWER_OFF.set(Boolean.TRUE);
    try {
      return stage.get();
    } finally {
      RADICAL_TOWER_OFF.set(old);
    }
  }

  private RischNorman() {}

  /**
   * Try Risch-Norman integration.
   *
   * @param integrand the integrand
   * @param x the integration variable
   * @param engine the evaluation engine
   * @return the antiderivative or {@link F#NIL}
   */
  public static IExpr integrate(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!Config.INTEGRATE_ALGORITHM_RISCH_NORMAN || ACTIVE.get().booleanValue()) {
      return F.NIL;
    }
    ACTIVE.set(Boolean.TRUE);
    final long deadline = System.currentTimeMillis()
        + MachineProfile.millis(Config.INTEGRATE_RISCH_NORMAN_TIMELIMIT_MILLIS);
    try {
      if (integrand.hasRadicalIn(x)) {
        // one square root in the tower (and roots which flatten into a generator)
        return RischNormanRadical.integrate(integrand, x, engine, System.currentTimeMillis()
            + MachineProfile.millis(Config.INTEGRATE_RISCH_NORMAN_RADICAL_TIMELIMIT_MILLIS));
      }
      final IExpr[] factored = constantFactor(integrand, x, engine);
      if (factored != null) {
        // E^(-I)*(...): numeric coefficients in the linear system of the ansatz; the integrand
        // divided by the factor is the same tower, so it is the only attempt
        final IExpr result = integrateTerms(factored[1], x, engine, deadline);
        return result.isPresent() ? engine.evaluate(F.Times(factored[0], result)) : F.NIL;
      }
      return integrateTerms(integrand, x, engine, deadline);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    } finally {
      ACTIVE.set(Boolean.FALSE);
    }
  }

  /**
   * Is <code>f</code> a function of a root and at least one <code>Log</code>, <code>Exp</code> or
   * <code>Tan</code>? That is the mixed class the rules leave unanswered, for which
   * {@link #integrate(IExpr, IExpr, EvalEngine)} is worth a try after them.
   */
  public static boolean isRadicalTower(IExpr f, IExpr x) {
    if (RADICAL_TOWER_OFF.get().booleanValue() || !f.hasRadicalIn(x)) {
      return false;
    }
    return hasTowerKernel(f, x);
  }

  /**
   * Is <code>f</code> a function of <code>Log</code>, <code>Exp</code> or <code>Tan</code> kernels
   * without a root? A sum of such terms, like the derivative of
   * <code>x*E^x/(1+E^x)</code>, is split by the rules into terms which are not elementary on their
   * own; {@link #integrate(IExpr, IExpr, EvalEngine)} takes the integrand as a whole.
   */
  public static boolean isTranscendentalTower(IExpr f, IExpr x) {
    if (RADICAL_TOWER_OFF.get().booleanValue() || f.hasRadicalIn(x)) {
      return false;
    }
    return hasTowerKernel(f, x);
  }

  /**
   * Is <code>f</code> a function of a <code>Tan(u)</code> or <code>Tanh(u)</code> and of another
   * kernel - an exponential, a logarithm or a tangent of another argument - without a root and
   * without parameters, like the derivative of <code>x*E^x/(1+Tanh(x)/x)</code>? The conditions
   * of the rules simplify ever larger expressions for these without an answer, and the parallel
   * integration settles them in a fraction of a second. A tangent of an exponential or logarithm,
   * <code>E^x*Tan(E^x)</code>, is a substitution the rules write better; a parameter makes the
   * linear system of the ansatz symbolic and slow.
   */
  public static boolean isMixedTangentTower(IExpr f, IExpr x) {
    if (RADICAL_TOWER_OFF.get().booleanValue() || f.hasRadicalIn(x)) {
      return false;
    }
    final Set<IExpr> tangents = polynomialTangentsWithoutParameters(f, x);
    if (tangents == null) {
      return false;
    }
    if (tangents.size() > 1) {
      return true;
    }
    return !f.isFree(e -> (e.isAST(S.Log, 2) || (e.isPower() && e.base().isE()))
        && !e.isFree(x, true), true);
  }

  /**
   * Is <code>f</code> a function of square roots of one polynomial in <code>x</code> and of
   * <code>Tan(u)</code> or <code>Tanh(u)</code> kernels with polynomial arguments, without
   * parameters, like the derivative of <code>Sqrt(x)*Tan(x)*Tanh(x)</code>? The rules split such
   * integrands into terms which aren't elementary on their own and spend their budget on them,
   * while the parallel integration over the radical tower answers or gives up in about a second.
   */
  public static boolean isRadicalTangentTower(IExpr f, IExpr x) {
    if (RADICAL_TOWER_OFF.get().booleanValue() || !f.hasRadicalIn(x)
        || polynomialTangentsWithoutParameters(f, x) == null) {
      return false;
    }
    // the roots are roots of polynomials in x, and of only one of them
    final Set<IExpr> radicands = new HashSet<>();
    final boolean otherRoot = !f.isFree(e -> {
      if (e.isPower() && e.exponent().isFraction() && !e.base().isFree(x, true)) {
        radicands.add(e.base());
        return !e.base().isPolynomial(x);
      }
      return false;
    }, true);
    return !otherRoot && radicands.size() == 1;
  }

  /**
   * The tangents <code>Tan(u)</code> and <code>Tanh(u)</code> of <code>f</code> if there is one,
   * every <code>u</code> is a polynomial in <code>x</code> and <code>f</code> has no symbol but
   * <code>x</code>.
   *
   * @return <code>null</code> otherwise
   */
  private static Set<IExpr> polynomialTangentsWithoutParameters(IExpr f, IExpr x) {
    final Set<IExpr> tangents = tangentArguments(f, x);
    if (tangents.isEmpty()) {
      return null;
    }
    for (IExpr tangent : tangents) {
      if (!tangent.first().isPolynomial(x)) {
        return null;
      }
    }
    if (!f.isFree(e -> e.isSymbol() && !e.equals(x) && !(e instanceof IBuiltInSymbol), true)) {
      return null;
    }
    return tangents;
  }

  private static IExpr integrateTerms(IExpr integrand, IExpr x, EvalEngine engine,
      long deadline) {
    final IExpr result = integrateInternal(integrand, x, engine, deadline);
    return result.isPresent() ? result : integrateByExponentials(integrand, x, engine, deadline);
  }

  /**
   * A constant factor <code>c</code> other than a number which all terms of the sum
   * <code>integrand</code> have, like <code>E^(-I)</code>, even inside an exponential
   * <code>E^(-I+I*x)</code>.
   *
   * @return <code>{c, integrand/c}</code> with no constant factor but numbers left in the terms,
   *         or <code>null</code>
   */
  private static IExpr[] constantFactor(IExpr integrand, IExpr x, EvalEngine engine) {
    if (!integrand.isPlus() || !integrand.first().isTimes()) {
      return null;
    }
    final IASTAppendable factor = F.TimesAlloc(2);
    for (IExpr arg : (IAST) integrand.first()) {
      if (!arg.isNumber() && arg.isFree(x, true)) {
        factor.append(arg);
      }
    }
    if (factor.isEmpty()) {
      return null;
    }
    final IExpr c = factor.oneIdentity1();
    final IExpr inverse = engine.evaluate(F.Power(c, F.CN1));
    final IASTAppendable divided = F.PlusAlloc(integrand.argSize());
    for (IExpr term : (IAST) integrand) {
      final IExpr quotient = engine.evaluate(F.Times(inverse, term));
      if ((quotient.isTimes()
          && ((IAST) quotient).exists(arg -> !arg.isNumber() && arg.isFree(x, true)))
          || (!quotient.isNumber() && quotient.isFree(x, true))) {
        return null;
      }
      divided.append(quotient);
    }
    return new IExpr[] {c, divided};
  }

  /**
   * Integrate the terms of <code>integrand</code> group by group, the terms of a group having the
   * same exponentials (up to a constant factor and summand in the exponent). The derivative of
   * <code>E^u*R+S</code> keeps <code>E^u</code> in every term of the first part, so the groups of
   * an elementary integrand are often elementary on their own and need much smaller ansatzes than
   * the whole.
   *
   * @return the sum of the antiderivatives of all groups, or {@link F#NIL} if there is only one
   *         group or a group has none
   */
  private static IExpr integrateByExponentials(IExpr integrand, IExpr x, EvalEngine engine,
      long deadline) {
    if (integrand.leafCount() > MAX_GROUPING_LEAVES) {
      return F.NIL;
    }
    final IExpr expanded = engine.evaluate(F.Expand(integrand));
    if (!expanded.isPlus() || expanded.leafCount() > 4 * MAX_GROUPING_LEAVES) {
      return F.NIL;
    }
    final Map<Set<IExpr>, IASTAppendable> groups = new LinkedHashMap<>();
    for (IExpr term : (IAST) expanded) {
      final Set<IExpr> key = new HashSet<>();
      term.isFree(e -> {
        if (e.isPower() && e.base().isE() && !e.exponent().isFree(x, true)) {
          key.add(exponentClass(e.exponent(), x));
        }
        return false;
      }, true);
      groups.computeIfAbsent(key, k -> F.PlusAlloc(4)).append(term);
    }
    if (groups.size() < 2) {
      return F.NIL;
    }
    final IASTAppendable sum = F.PlusAlloc(groups.size());
    for (IASTAppendable group : groups.values()) {
      if (System.currentTimeMillis() > deadline) {
        return F.NIL;
      }
      final IExpr part = integrateInternal(group.oneIdentity0(), x, engine, deadline);
      if (part.isNIL()) {
        return F.NIL;
      }
      sum.append(part);
    }
    return engine.evaluate(sum);
  }

  /** The exponent without its summands free of <code>x</code> and without a number factor. */
  private static IExpr exponentClass(IExpr exponent, IExpr x) {
    IExpr u = exponent;
    if (u.isPlus()) {
      final IASTAppendable dependent = F.PlusAlloc(u.argSize());
      for (IExpr arg : (IAST) u) {
        if (!arg.isFree(x, true)) {
          dependent.append(arg);
        }
      }
      u = dependent.oneIdentity0();
    }
    if (u.isTimes() && u.first().isNumber()) {
      u = ((IAST) u).rest().oneIdentity1();
    }
    return u;
  }

  private static boolean hasTowerKernel(IExpr f, IExpr x) {
    return !f.isFree(e -> (e.isAST(S.Log, 2) || e.isAST(S.Tan, 2) || e.isAST(S.Tanh, 2)
        || e.isAST(S.Cot, 2) || e.isAST(S.Coth, 2) || (e.isPower() && e.base().isE()))
        && !e.isFree(x, true), true);
  }

  private static IExpr integrateInternal(IExpr integrand, IExpr x, EvalEngine engine,
      long deadline) {
    // 1. collect the transcendental kernels
    // Sec(u)^2 is 1+Tan(u)^2 over a tower with Tan(u): the derivative of Tan(u) and of E^Tan(u)
    // must be rational in the kernels
    final Set<IExpr> tangentArgs = tangentArguments(integrand, x);
    integrand = tangentForm(integrand, tangentArgs, engine);
    List<IExpr> kernels = collectKernels(integrand, x);
    // exponentials with commensurable exponents are powers of one generator
    Map<IExpr, IExpr[]> members = exponentBasis(kernels, x, engine);
    if (members == null) {
      members = commonExponentials(kernels, engine);
    }
    if (kernels.isEmpty() || kernels.size() > MAX_KERNELS) {
      return F.NIL;
    }
    // kernels sorted by decreasing leaf count, so nested kernels are replaced first
    kernels.sort(Comparator.comparingLong(IExpr::leafCount).reversed());

    // 2. replace kernels by dummy symbols
    ISymbol[] dummies = new ISymbol[kernels.size()];
    for (int i = 0; i < dummies.length; i++) {
      dummies[i] = F.Dummy("rn$" + i);
    }
    // the kernels first: a member inside a kernel, E^(2*x) in Log(1+E^(2*x)), stays with it
    IExpr substituted = replaceMembers(replaceKernels(integrand, kernels, dummies), members,
        kernels, dummies);
    if (!isRationalIn(substituted, x)) {
      return F.NIL;
    }
    // 3. derivatives of the kernels, expressed in x and the dummies
    IExpr[] derivatives = new IExpr[kernels.size()];
    for (int i = 0; i < kernels.size(); i++) {
      IExpr d = tangentForm(engine.evaluate(F.D(kernels.get(i), x)), tangentArgs, engine);
      d = replaceMembers(replaceKernels(d, kernels, dummies), members, kernels, dummies);
      if (!isRationalIn(d, x)) {
        return F.NIL;
      }
      derivatives[i] = d;
    }

    // 4. build the ansatz
    IExpr together = engine.evaluate(F.Together(substituted));
    IExpr numer = engine.evaluate(F.Expand(F.Numerator(together)));
    IExpr denom = engine.evaluate(F.Expand(F.Denominator(together)));

    IASTAppendable varsList = F.ListAlloc(dummies.length + 1);
    varsList.append(x);
    for (ISymbol dummy : dummies) {
      varsList.append(dummy);
    }

    // degree bounds per variable
    int[] bounds = new int[dummies.length + 1];
    int[] tightBounds = new int[dummies.length + 1];
    for (int v = 0; v < bounds.length; v++) {
      IExpr var = varsList.get(v + 1);
      int dn = degree(numer, var, engine);
      int dd = degree(denom, var, engine);
      if (dn < 0 || dd < 0) {
        return F.NIL;
      }
      final int d = Math.max(dn, dd);
      bounds[v] = d + 2;
      tightBounds[v] = v == 0 ? d + 1 : tightBound(kernels.get(v - 1), d);
    }
    long count = monomialCount(bounds);
    if (count > MAX_UNKNOWNS) {
      // the bounds by the way each kind of kernel changes the degree under differentiation: the
      // derivative of a polynomial in E^u has its degree, the one in Tan(u) a degree more
      bounds = tightBounds;
      count = monomialCount(bounds);
      if (count > MAX_UNKNOWNS) {
        return F.NIL;
      }
    }

    List<IExpr> unknowns = new ArrayList<>();
    IASTAppendable ansatzNumer = F.PlusAlloc((int) count);
    buildMonomials(varsList, bounds, new int[bounds.length], 0, ansatzNumer, unknowns);

    // logarithmic candidates: irreducible factors of the denominator and the special
    // polynomials of Tan/Tanh kernels
    Set<IExpr> logCandidates = new LinkedHashSet<>();
    if (!denom.isOne()) {
      IExpr factored = engine.evaluate(F.FactorList(denom));
      if (factored.isList()) {
        for (IExpr pair : (IAST) factored) {
          if (pair.isList2()) {
            IExpr factor = pair.first();
            if (!factor.isNumber()) {
              logCandidates.add(factor);
            }
          }
        }
      }
    }
    for (int i = 0; i < kernels.size(); i++) {
      IExpr kernel = kernels.get(i);
      if (kernel.isAST(S.Tan, 2)) {
        logCandidates.add(F.Plus(F.C1, F.Sqr(dummies[i])));
      } else if (kernel.isAST(S.Tanh, 2)) {
        logCandidates.add(F.Subtract(F.C1, F.Sqr(dummies[i])));
      } else if (kernel.isAST(S.Log, 2)) {
        logCandidates.add(dummies[i]);
      }
    }

    IASTAppendable ansatz = F.PlusAlloc(logCandidates.size() + 1);
    ansatz.append(F.Divide(ansatzNumer, denom));
    for (IExpr candidate : logCandidates) {
      ISymbol bj = F.Dummy("rn$b" + unknowns.size());
      unknowns.add(bj);
      ansatz.append(F.Times(bj, F.Log(candidate)));
      if (unknowns.size() > MAX_UNKNOWNS) {
        return F.NIL;
      }
    }

    if (System.currentTimeMillis() > deadline) {
      return F.NIL;
    }

    // 5. total derivative of the ansatz: dF/dx + sum_j dF/dtheta_j * theta_j'
    IASTAppendable totalDerivative = F.PlusAlloc(dummies.length + 1);
    totalDerivative.append(F.D(ansatz, x));
    for (int i = 0; i < dummies.length; i++) {
      totalDerivative.append(F.Times(F.D(ansatz, dummies[i]), derivatives[i]));
    }
    IExpr eqNumer = clearedNumerator(engine.evaluate(F.Subtract(totalDerivative, substituted)),
        engine, deadline);
    if (eqNumer.isNIL()) {
      return F.NIL;
    }

    if (System.currentTimeMillis() > deadline) {
      return F.NIL;
    }

    // 6. collect the coefficients of the monomials in (x, dummies); each must vanish
    IExpr coefficientRules = engine.evaluate(F.CoefficientRules(eqNumer, varsList));
    if (!coefficientRules.isList()) {
      return F.NIL;
    }
    IASTAppendable equations = F.ListAlloc(((IAST) coefficientRules).argSize());
    for (IExpr rule : (IAST) coefficientRules) {
      if (rule.isRuleAST()) {
        equations.append(F.Equal(rule.second(), F.C0));
      }
    }
    if (equations.isEmpty()) {
      return F.NIL;
    }
    IASTAppendable unknownsList = F.ListAlloc(unknowns.size());
    for (IExpr unknown : unknowns) {
      unknownsList.append(unknown);
    }

    // 7. solve the linear system; numeric coefficients directly, hundreds of equations are usual
    IExpr rules = ExactLinearSystem.solve(equations, unknownsList, engine);
    if (rules == null) {
      IExpr solution = engine.evaluateNIL(F.SolveDistinct(equations, unknownsList));
      if (solution.isNIL() || !solution.isListOfLists() || solution.argSize() == 0) {
        return F.NIL;
      }
      rules = solution.first();
    } else if (((IAST) rules).isEmpty()) {
      return F.NIL;
    }
    IExpr resolved = engine.evaluate(F.ReplaceAll(ansatz, rules));
    // remaining free coefficients are set to zero
    for (IExpr unknown : unknowns) {
      resolved = F.subst(resolved, unknown, F.C0);
    }
    resolved = engine.evaluate(resolved);
    if (resolved.isZero() || !resolved.isFree(S.Solve)) {
      return F.NIL;
    }
    // the rational part in its lowest terms: (t*x+t^2*x)/(1+t)^2 is x-x/(1+t)
    resolved = cancelRationalPart(resolved, dummies, engine);
    // 8. back-substitute the kernels
    for (int i = dummies.length - 1; i >= 0; i--) {
      resolved = F.subst(resolved, dummies[i], kernels.get(i));
    }
    return engine.evaluate(resolved);
  }

  /**
   * The terms of <code>expr</code> without a logarithm over one denominator with the common
   * factors cancelled - the ansatz is written over the denominator of the integrand, which has
   * factors the antiderivative doesn't need - and then as partial fractions in the first kernel
   * of the denominator, as the rules write it: <code>x*t/(2*(2+t))</code> is
   * <code>x/2-x/(2+t)</code>.
   */
  private static IExpr cancelRationalPart(IExpr expr, ISymbol[] dummies, EvalEngine engine) {
    IASTAppendable rational = F.PlusAlloc(expr.isPlus() ? expr.argSize() : 1);
    IASTAppendable rest = F.PlusAlloc(expr.isPlus() ? expr.argSize() + 1 : 2);
    for (IExpr term : expr.isPlus() ? (IAST) expr : F.List(expr)) {
      if (term.isFree(S.Log, true)) {
        rational.append(term);
      } else {
        rest.append(term);
      }
    }
    if (rational.argSize() == 0) {
      return expr;
    }
    IExpr cancelled = engine.evaluate(F.Cancel(F.Together(rational.oneIdentity0())));
    IExpr numerator = engine.evaluate(F.Numerator(cancelled));
    IExpr denominator = engine.evaluate(F.Denominator(cancelled));
    for (ISymbol dummy : dummies) {
      if (!denominator.isFree(dummy)) {
        // the polynomial part in the kernel and a proper fraction
        IExpr quotientRemainder =
            engine.evaluate(F.PolynomialQuotientRemainder(numerator, denominator, dummy));
        if (quotientRemainder.isList2() && !quotientRemainder.first().isZero()) {
          cancelled = engine.evaluate(F.Plus(quotientRemainder.first(),
              F.Divide(quotientRemainder.second(), denominator)));
        }
        break;
      }
    }
    rest.append(cancelled);
    return engine.evaluate(rest.oneIdentity0());
  }

  /**
   * The numerator of a rational function over a common multiple of the denominators of its parts,
   * multiplied out. The numerator over a multiple of the lowest denominator has the same zeros in
   * the unknowns, so no gcd is cancelled: <code>Together</code> takes the gcd of polynomials in all
   * the unknowns of the ansatz, which needed seconds for 17 of them and exhausted the memory for a
   * tower with an inverse tangent.
   *
   * @return {@link F#NIL} if the deadline passed
   */
  private static IExpr clearedNumerator(IExpr sum, EvalEngine engine, long deadline) {
    Fraction fraction = Fraction.of(sum, deadline);
    if (fraction == null) {
      return F.NIL;
    }
    return engine.evaluate(F.Expand(fraction.numerator));
  }

  /**
   * A numerator over a denominator kept as its factors and their exponents. A sum is put over the
   * least common multiple of the factors of its terms, compared by their form.
   */
  private static final class Fraction {
    final IExpr numerator;
    final Map<IExpr, Integer> denominator;

    private Fraction(IExpr numerator, Map<IExpr, Integer> denominator) {
      this.numerator = numerator;
      this.denominator = denominator;
    }

    /** @return <code>null</code> if the deadline passed */
    static Fraction of(IExpr expr, long deadline) {
      if (System.currentTimeMillis() > deadline) {
        return null;
      }
      if (expr.isPlus()) {
        IAST plus = (IAST) expr;
        List<Fraction> terms = new ArrayList<>(plus.argSize());
        Map<IExpr, Integer> lcm = new LinkedHashMap<>();
        for (IExpr term : plus) {
          Fraction fraction = of(term, deadline);
          if (fraction == null) {
            return null;
          }
          terms.add(fraction);
          fraction.denominator.forEach((base, exponent) -> lcm.merge(base, exponent, Math::max));
        }
        IASTAppendable numerator = F.PlusAlloc(terms.size());
        for (Fraction fraction : terms) {
          IASTAppendable product = F.TimesAlloc(lcm.size() + 1);
          product.append(fraction.numerator);
          lcm.forEach((base, exponent) -> appendPower(product, base,
              exponent - fraction.denominator.getOrDefault(base, 0)));
          numerator.append(product.oneIdentity1());
        }
        return new Fraction(numerator.oneIdentity0(), lcm);
      }
      if (expr.isTimes()) {
        IAST times = (IAST) expr;
        IASTAppendable numerator = F.TimesAlloc(times.argSize());
        Map<IExpr, Integer> denominator = new LinkedHashMap<>();
        for (IExpr factor : times) {
          Fraction fraction = of(factor, deadline);
          if (fraction == null) {
            return null;
          }
          numerator.append(fraction.numerator);
          fraction.denominator
              .forEach((base, exponent) -> denominator.merge(base, exponent, Integer::sum));
        }
        return new Fraction(numerator.oneIdentity1(), denominator);
      }
      if (expr.isPower() && expr.exponent().isInteger()) {
        final int k = expr.exponent().toIntDefault();
        if (k != Integer.MIN_VALUE && k != 0) {
          Fraction base = of(expr.base(), deadline);
          if (base == null) {
            return null;
          }
          final int n = Math.abs(k);
          if (k > 0) {
            Map<IExpr, Integer> denominator = new LinkedHashMap<>();
            base.denominator.forEach((b, exponent) -> denominator.put(b, exponent * n));
            return new Fraction(F.Power(base.numerator, F.ZZ(n)), denominator);
          }
          // the reciprocal: the factors of the denominator come up, the numerator goes down
          IASTAppendable numerator = F.TimesAlloc(base.denominator.size() + 1);
          numerator.append(F.C1);
          base.denominator.forEach((b, exponent) -> appendPower(numerator, b, exponent * n));
          Map<IExpr, Integer> denominator = new LinkedHashMap<>();
          for (IExpr factor : base.numerator.isTimes() ? (IAST) base.numerator
              : F.List(base.numerator)) {
            denominator.merge(factor, n, Integer::sum);
          }
          return new Fraction(numerator.oneIdentity1(), denominator);
        }
      }
      return new Fraction(expr, new LinkedHashMap<>());
    }

    private static void appendPower(IASTAppendable product, IExpr base, int exponent) {
      if (exponent == 1) {
        product.append(base);
      } else if (exponent > 1) {
        product.append(F.Power(base, F.ZZ(exponent)));
      }
    }
  }

  /**
   * The degree of the antiderivative's numerator in a kernel, if the integrand has degree
   * <code>d</code> in it.
   */
  private static int tightBound(IExpr kernel, int d) {
    if (kernel.isPower() && kernel.base().isE()) {
      return d;
    }
    if (kernel.isAST(S.Tan, 2) || kernel.isAST(S.Tanh, 2)) {
      return Math.max(d - 1, 1);
    }
    return d + 1;
  }

  /** The number of monomials with the exponents <code>0..bounds[v]</code> in each variable. */
  private static long monomialCount(int[] bounds) {
    long count = 1;
    for (int bound : bounds) {
      count *= (bound + 1);
      if (count > MAX_UNKNOWNS) {
        return count;
      }
    }
    return count;
  }

  /** Determine the polynomial degree of <code>expr</code> in <code>var</code>. */
  private static int degree(IExpr expr, IExpr var, EvalEngine engine) {
    IExpr exponent = engine.evaluate(F.Exponent(expr, var));
    int degree = exponent.toIntDefault();
    if (degree == Integer.MIN_VALUE || degree < 0) {
      return expr.isFree(var, true) ? 0 : -1;
    }
    return degree;
  }

  /** Recursively generate all candidate monomials with undetermined coefficients. */
  private static void buildMonomials(IAST vars, int[] bounds, int[] exponents, int index,
      IASTAppendable ansatzNumer, List<IExpr> unknowns) {
    if (index == bounds.length) {
      ISymbol c = F.Dummy("rn$c" + unknowns.size());
      unknowns.add(c);
      IASTAppendable monomial = F.TimesAlloc(bounds.length + 1);
      monomial.append(c);
      for (int v = 0; v < bounds.length; v++) {
        if (exponents[v] > 0) {
          monomial.append(F.Power(vars.get(v + 1), F.ZZ(exponents[v])));
        }
      }
      ansatzNumer.append(monomial.oneIdentity1());
      return;
    }
    for (int e = 0; e <= bounds[index]; e++) {
      exponents[index] = e;
      buildMonomials(vars, bounds, exponents, index + 1, ansatzNumer, unknowns);
    }
    exponents[index] = 0;
  }

  /**
   * Exponential kernels whose exponents have rational ratios, <code>E^x</code> and
   * <code>E^(2*x)</code>, are algebraically dependent: an ansatz with a symbol for each of them
   * cannot represent <code>E^(2*x) == (E^x)^2</code>. They are replaced in <code>kernels</code> by
   * the one exponential <code>E^g</code> of which they are integer powers.
   *
   * @return the replaced kernels mapped to their generator and the integer power of it
   */
  private static Map<IExpr, IExpr[]> commonExponentials(List<IExpr> kernels,
      EvalEngine engine) {
    Map<IExpr, IExpr[]> members = new HashMap<>();
    List<IExpr> exponentials = new ArrayList<>();
    for (IExpr kernel : kernels) {
      if (kernel.isPower() && kernel.base().isE()) {
        exponentials.add(kernel);
      }
    }
    boolean[] done = new boolean[exponentials.size()];
    for (int i = 0; i < exponentials.size(); i++) {
      if (done[i]) {
        continue;
      }
      IExpr first = exponentials.get(i).exponent();
      List<Integer> group = new ArrayList<>();
      List<IRational> ratios = new ArrayList<>();
      for (int j = i; j < exponentials.size(); j++) {
        IExpr ratio =
            engine.evaluate(F.Together(F.Divide(exponentials.get(j).exponent(), first)));
        if (!done[j] && ratio.isRational()) {
          group.add(j);
          ratios.add((IRational) ratio);
        }
      }
      if (group.size() < 2) {
        continue;
      }
      // the generator exponent: first times the gcd of the ratios
      IInteger numeratorGcd = F.C0;
      IInteger denominatorLcm = F.C1;
      for (IRational r : ratios) {
        numeratorGcd = numeratorGcd.gcd(r.numerator());
        denominatorLcm = denominatorLcm.lcm(r.denominator());
      }
      IRational unit = F.QQ(numeratorGcd, denominatorLcm);
      IExpr generator = engine.evaluate(F.Exp(F.Times(first, unit)));
      for (int k = 0; k < group.size(); k++) {
        int j = group.get(k);
        done[j] = true;
        IExpr member = exponentials.get(j);
        if (!member.equals(generator)) {
          kernels.remove(member);
          members.put(member, new IExpr[] {generator, ratios.get(k).divideBy(unit).normalize()});
        }
      }
      if (!kernels.contains(generator)) {
        kernels.add(generator);
      }
    }
    return members;
  }

  /**
   * Exponentials of sums like <code>E^(x+x^2)</code>, <code>E^(2*x+x^2)</code> and
   * <code>E^(3*x+x^3)</code> are products of powers of the exponentials of the terms,
   * <code>E^x, E^(x^2), E^(x^3)</code>. If those are fewer than the exponentials, they replace
   * them in <code>kernels</code>, each with the gcd of its coefficients.
   *
   * @return the replaced kernels mapped to pairs of a generator and its integer power (and a pair
   *         {@link F#NIL} with a constant factor), or <code>null</code> if the exponentials are
   *         not fewer than their terms
   */
  private static Map<IExpr, IExpr[]> exponentBasis(List<IExpr> kernels, IExpr x,
      EvalEngine engine) {
    final List<IExpr> exponentials = new ArrayList<>();
    for (IExpr kernel : kernels) {
      if (kernel.isPower() && kernel.base().isE()) {
        exponentials.add(kernel);
      }
    }
    if (exponentials.size() < 2) {
      return null;
    }
    // per exponential: its terms as monomial -> rational coefficient, and its constant summand
    final List<Map<IExpr, IRational>> terms = new ArrayList<>();
    final List<IExpr> constants = new ArrayList<>();
    final Map<IExpr, IRational[]> units = new LinkedHashMap<>();
    for (IExpr exponential : exponentials) {
      final IExpr exponent = engine.evaluate(F.Expand(exponential.exponent()));
      final Map<IExpr, IRational> coefficients = new LinkedHashMap<>();
      final IASTAppendable constant = F.PlusAlloc(2);
      for (IExpr term : exponent.isPlus() ? (IAST) exponent : F.list(exponent)) {
        if (term.isFree(x, true)) {
          constant.append(term);
          continue;
        }
        IRational coefficient = F.C1;
        IExpr monomial = term;
        if (term.isTimes() && term.first().isNumber()) {
          if (!term.first().isRational()) {
            // E^(I*x) and E^(2*I*x): complex multiples of one monomial are left to the common
            // exponentials of rational ratio
            return null;
          }
          coefficient = (IRational) term.first();
          monomial = ((IAST) term).rest().oneIdentity1();
        }
        coefficients.merge(monomial, coefficient, (a, b) -> a.add(b));
      }
      terms.add(coefficients);
      constants.add(constant.oneIdentity0());
      for (Map.Entry<IExpr, IRational> entry : coefficients.entrySet()) {
        final IRational c = entry.getValue();
        units.merge(entry.getKey(), new IRational[] {c.numerator(), c.denominator()},
            (a, b) -> new IRational[] {((IInteger) a[0]).gcd((IInteger) b[0]),
                ((IInteger) a[1]).lcm((IInteger) b[1])});
      }
    }
    if (units.size() >= exponentials.size()) {
      return null;
    }
    final Map<IExpr, IExpr> generators = new LinkedHashMap<>();
    final Map<IExpr, IRational> unitOf = new HashMap<>();
    for (Map.Entry<IExpr, IRational[]> entry : units.entrySet()) {
      final IRational unit = F.QQ((IInteger) entry.getValue()[0], (IInteger) entry.getValue()[1]);
      unitOf.put(entry.getKey(), unit);
      generators.put(entry.getKey(), engine.evaluate(F.Exp(F.Times(unit, entry.getKey()))));
    }
    final Map<IExpr, IExpr[]> members = new HashMap<>();
    for (int i = 0; i < exponentials.size(); i++) {
      final IExpr exponential = exponentials.get(i);
      kernels.remove(exponential);
      final Map<IExpr, IRational> coefficients = terms.get(i);
      if (coefficients.size() == 1 && constants.get(i).isZero()) {
        final Map.Entry<IExpr, IRational> only = coefficients.entrySet().iterator().next();
        if (generators.get(only.getKey()).equals(exponential)) {
          continue;
        }
      }
      final IExpr[] pairs = new IExpr[2 * coefficients.size() + 2];
      int k = 0;
      for (Map.Entry<IExpr, IRational> entry : coefficients.entrySet()) {
        pairs[k++] = generators.get(entry.getKey());
        pairs[k++] = entry.getValue().divideBy(unitOf.get(entry.getKey())).normalize();
      }
      pairs[k++] = F.NIL;
      pairs[k] = engine.evaluate(F.Exp(constants.get(i)));
      members.put(exponential, pairs);
    }
    for (IExpr generator : generators.values()) {
      if (!kernels.contains(generator)) {
        kernels.add(generator);
      }
    }
    return members;
  }

  /**
   * Replace the exponentials which {@link #commonExponentials(List, EvalEngine)} or
   * {@link #exponentBasis(List, IExpr, EvalEngine)} took out of the kernels by the product of the
   * powers of the dummy symbols of their generators (and a constant factor).
   */
  private static IExpr replaceMembers(IExpr expr, Map<IExpr, IExpr[]> members,
      List<IExpr> kernels, ISymbol[] dummies) {
    IExpr result = expr;
    for (Map.Entry<IExpr, IExpr[]> entry : members.entrySet()) {
      final IExpr[] pairs = entry.getValue();
      final IASTAppendable product = F.TimesAlloc(pairs.length / 2);
      boolean complete = true;
      for (int k = 0; k + 1 < pairs.length; k += 2) {
        if (pairs[k].isNIL()) {
          product.append(pairs[k + 1]);
          continue;
        }
        int index = kernels.indexOf(pairs[k]);
        if (index < 0) {
          complete = false;
          break;
        }
        product.append(F.Power(dummies[index], pairs[k + 1]));
      }
      if (complete) {
        result = F.subst(result, entry.getKey(), product.oneIdentity1());
      }
    }
    return result;
  }

  /** The <code>Tan(u)</code> and <code>Tanh(u)</code> with <code>x</code> in <code>u</code>. */
  private static Set<IExpr> tangentArguments(IExpr expr, IExpr x) {
    final Set<IExpr> args = new LinkedHashSet<>();
    // a predicate which never matches visits every subexpression
    expr.isFree(e -> {
      if (e.isAST1() && !e.first().isFree(x, true)) {
        if (e.isAST(S.Tan, 2) || e.isAST(S.Tanh, 2)) {
          args.add(e);
        } else if (e.isAST(S.Cot, 2) || e.isAST(S.Csc, 2) || e.isAST(S.Sec, 2)) {
          // rational in Tan(u) together with the other functions of u, if Sec(u) occurs squared
          args.add(F.Tan(e.first()));
        } else if (e.isAST(S.Coth, 2) || e.isAST(S.Csch, 2) || e.isAST(S.Sech, 2)) {
          args.add(F.Tanh(e.first()));
        }
      }
      return false;
    }, true);
    return args;
  }

  /**
   * Write the functions of each <code>u</code> with a tangent in <code>tangents</code> as rational
   * functions of <code>Tan(u)</code> resp. <code>Tanh(u)</code>, if they occur only with an even
   * total power of <code>Sec(u)</code> resp. <code>Sech(u)</code>: <code>Csch(u)*Sech(u)</code> is
   * <code>1/Tanh(u)</code>, <code>Csc(u)^2</code> is <code>(1+Tan(u)^2)/Tan(u)^2</code>. Otherwise
   * only the even powers of <code>Sec(u), Cos(u), Sech(u), Cosh(u)</code> are written so, see
   * {@link #tangentSquares(IExpr, Set, EvalEngine)}.
   */
  private static IExpr tangentForm(IExpr expr, Set<IExpr> tangents, EvalEngine engine) {
    IExpr result = expr;
    for (IExpr tangent : tangents) {
      final IExpr u = tangent.first();
      final boolean circular = tangent.isAST(S.Tan, 2);
      final ISymbol t = F.Dummy("rn$t");
      final ISymbol sec = F.Dummy("rn$s");
      final boolean[] changed = new boolean[1];
      IExpr replaced = F.subst(result, e -> {
        if (!e.isAST1() || !e.first().equals(u)) {
          return F.NIL;
        }
        final IExpr h = e.head();
        IExpr r = F.NIL;
        if (h == tangent.head()) {
          r = t;
        } else if (h == (circular ? S.Sec : S.Sech)) {
          r = sec;
        } else if (h == (circular ? S.Cos : S.Cosh)) {
          r = F.Power(sec, F.CN1);
        } else if (h == (circular ? S.Csc : S.Csch)) {
          r = F.Times(sec, F.Power(t, F.CN1));
        } else if (h == (circular ? S.Sin : S.Sinh)) {
          r = F.Times(t, F.Power(sec, F.CN1));
        } else if (h == (circular ? S.Cot : S.Coth)) {
          r = F.Power(t, F.CN1);
        }
        if (r.isPresent()) {
          changed[0] = true;
        }
        return r;
      });
      if (!changed[0]) {
        continue;
      }
      final IExpr square = circular ? F.Plus(F.C1, F.Sqr(t)) : F.Subtract(F.C1, F.Sqr(t));
      replaced = F.subst(engine.evaluate(replaced), e -> {
        if (e.isPower() && e.base().equals(sec) && e.exponent().isInteger()) {
          final int n = e.exponent().toIntDefault();
          if (n != Integer.MIN_VALUE && (n & 1) == 0) {
            return F.Power(square, F.ZZ(n / 2));
          }
        }
        return F.NIL;
      });
      if (replaced.isFree(sec)) {
        // the tangent itself stays unevaluated: 1/Tanh(u) is not written as Coth(u) again
        result = F.subst(replaced, t, tangent);
      }
    }
    return tangentSquares(result, tangents, engine);
  }

  /**
   * Write even powers of <code>Sec(u), Cos(u)</code> as powers of <code>1+Tan(u)^2</code> and
   * even powers of <code>Sech(u), Cosh(u)</code> as powers of <code>1-Tanh(u)^2</code>, if
   * <code>Tan(u)</code> or <code>Tanh(u)</code> is in <code>tangents</code>. The squares are even,
   * so <code>Tan(-u)</code>, which the evaluation may have made of <code>-Tan(u)</code>, serves
   * too.
   */
  private static IExpr tangentSquares(IExpr expr, Set<IExpr> tangents, EvalEngine engine) {
    if (tangents.isEmpty()) {
      return expr;
    }
    return F.subst(expr, e -> {
      if (e.isPower() && e.exponent().isInteger() && e.base().isAST1()) {
        final int n = e.exponent().toIntDefault();
        if (n == Integer.MIN_VALUE || (n & 1) != 0) {
          return F.NIL;
        }
        final IExpr base = e.base();
        final IExpr u = base.first();
        final int sign = base.isAST(S.Sec, 2) || base.isAST(S.Sech, 2) ? 1
            : base.isAST(S.Cos, 2) || base.isAST(S.Cosh, 2) ? -1 : 0;
        if (sign == 0) {
          return F.NIL;
        }
        final boolean circular = base.isAST(S.Sec, 2) || base.isAST(S.Cos, 2);
        IExpr tangent = circular ? F.Tan(u) : F.Tanh(u);
        if (!tangents.contains(tangent)) {
          final IExpr minusU = engine.evaluate(F.Negate(u));
          tangent = circular ? F.Tan(minusU) : F.Tanh(minusU);
          if (!tangents.contains(tangent)) {
            return F.NIL;
          }
        }
        final IExpr square =
            circular ? F.Plus(F.C1, F.Sqr(tangent)) : F.Subtract(F.C1, F.Sqr(tangent));
        return F.Power(square, F.ZZ(sign * n / 2));
      }
      return F.NIL;
    });
  }

  /** Replace each kernel (largest first) by its dummy symbol. */
  private static IExpr replaceKernels(IExpr expr, List<IExpr> kernels, ISymbol[] dummies) {
    IExpr result = expr;
    for (int i = 0; i < kernels.size(); i++) {
      result = F.subst(result, kernels.get(i), dummies[i]);
    }
    return result;
  }

  /**
   * Check that <code>expr</code> is rational in <code>x</code>; symbols, the dummy variables
   * among them, are free constants.
   */
  private static boolean isRationalIn(IExpr expr, IExpr x) {
    return expr.isRationalFunctionShape(e -> e.isNumber() || e.isSymbol() || e.equals(x));
  }

  /**
   * Collect the transcendental kernels of the integrand. For <code>Sin/Cos</code> and
   * <code>Sinh/Cosh</code> the partner function is added as well, because it occurs in the
   * derivative.
   */
  private static List<IExpr> collectKernels(IExpr integrand, IExpr x) {
    Set<IExpr> kernels = new LinkedHashSet<>();
    collectKernelsRecursive(integrand, x, kernels);
    List<IExpr> result = new ArrayList<>(kernels.size() + 2);
    result.addAll(kernels);
    for (IExpr kernel : kernels) {
      IExpr arg = kernel.first();
      if (kernel.isAST(S.Sin, 2)) {
        addIfAbsent(result, F.Cos(arg));
      } else if (kernel.isAST(S.Cos, 2)) {
        addIfAbsent(result, F.Sin(arg));
      } else if (kernel.isAST(S.Sinh, 2)) {
        addIfAbsent(result, F.Cosh(arg));
      } else if (kernel.isAST(S.Cosh, 2)) {
        addIfAbsent(result, F.Sinh(arg));
      }
    }
    return result;
  }

  private static void addIfAbsent(List<IExpr> list, IExpr expr) {
    if (!list.contains(expr)) {
      list.add(expr);
    }
  }

  private static void collectKernelsRecursive(IExpr expr, IExpr x, Set<IExpr> kernels) {
    if (expr.isFree(x, true)) {
      return;
    }
    if (expr.isAST()) {
      IAST ast = (IAST) expr;
      if (isKernel(ast, x)) {
        kernels.add(ast);
        // collect nested kernels inside the argument too
        collectKernelsRecursive(ast.arg1(), x, kernels);
        return;
      }
      if (ast.isPower()) {
        // E^u is normalized as Power(E, u)
        if (ast.base().isE() && !ast.exponent().isFree(x, true)) {
          kernels.add(ast);
          collectKernelsRecursive(ast.exponent(), x, kernels);
          return;
        }
        collectKernelsRecursive(ast.base(), x, kernels);
        if (!ast.exponent().isInteger()) {
          collectKernelsRecursive(ast.exponent(), x, kernels);
        }
        return;
      }
      for (int i = 1; i < ast.size(); i++) {
        collectKernelsRecursive(ast.get(i), x, kernels);
      }
    }
  }

  private static boolean isKernel(IAST ast, IExpr x) {
    if (ast.argSize() != 1 || ast.arg1().isFree(x, true)) {
      return false;
    }
    // an inverse tangent is a logarithmic kernel: its derivative u'/(1+u^2) or u'/(1-u^2) is
    // rational in the kernels of u
    return ast.head() == S.Log || ast.head() == S.Tan || ast.head() == S.Tanh || ast.head() == S.Sin
        || ast.head() == S.Cos || ast.head() == S.Sinh || ast.head() == S.Cosh
        || ast.head() == S.ArcTan || ast.head() == S.ArcCot || ast.head() == S.ArcTanh
        || ast.head() == S.ArcCoth;
  }
}
