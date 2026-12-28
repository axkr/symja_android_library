package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.function.BiFunction;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.JASIExpr;
import org.matheclipse.core.convert.JASModular;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.polynomials.AbsoluteFactors;
import org.matheclipse.core.polynomials.AlgebraicNumberUtils;
import org.matheclipse.core.polynomials.NumberFieldFactor;
import org.matheclipse.core.polynomials.UnivariateModularGCD;
import org.matheclipse.core.polynomials.longexponent.ExprPolynomialRing;
import edu.jas.poly.GenPolynomial;

public class IrreduciblePolynomialQ extends AbstractFunctionOptionEvaluator {

  public IrreduciblePolynomialQ() {}


  /**
   * The expression with a variable for each function call like <code>Sin(x)</code>, which isn't a
   * number.
   *
   * @return {@link F#NIL} if there is no such call or if a part of the expression is a statement, a
   *         rule or an association, which has no place in a polynomial
   */
  private static @AllowNIL IExpr kernelsToVariables(IExpr poly) {
    final Map<IExpr, IExpr> dummies = new HashMap<>();
    final boolean[] isStatement = {false};
    final IExpr inKernels = F.subst(poly, x -> {
      if (!x.isAST() || x.isPlus() || x.isTimes() || x.isPower() || x.isList()
          || x.isNumericFunction(true)) {
        return F.NIL;
      }
      if (x.isRuleAST() || x.isAssociation() || x.head().isComparatorFunctionSymbol()
          || x.head().isBooleanFormulaSymbol() || x.head().isPredicateFunctionSymbol()) {
        isStatement[0] = true;
        return F.NIL;
      }
      return dummies.computeIfAbsent(x, k -> F.Dummy("kernel" + dummies.size()));
    });
    return dummies.isEmpty() || isStatement[0] ? F.NIL : inKernels;
  }

  @Override
  public @AllowNIL IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
      IAST originalAST) {
    IExpr poly = ast.arg1();
    if (options[2].isInteger() && JASModular.isModpMessage(S.IrreduciblePolynomialQ, options[2])) {
      return F.NIL;
    }

    // Find the variables of the expression
    VariablesSet variablesSet = new VariablesSet(poly);
    IAST variables = variablesSet.getVarList();

    // Constants are never irreducible polynomials (units / zero / non-unit integers all map to
    // False).
    if (variables.argSize() == 0) {
      return S.False;
    }

    // Check if the given expression is structurally a polynomial
    IExpr isPoly = engine.evaluate(F.PolynomialQ(poly, variables));
    if (!isPoly.isTrue()) {
      final IExpr inKernels = kernelsToVariables(poly);
      if (inKernels.isPresent() && engine.evalTrue(
          F.PolynomialQ(inKernels, new VariablesSet(inKernels).getVarList()))) {
        return ast.setAtCopy(1, inKernels);
      }
      // `1` is not a polynomial.
      return Errors.printMessage(S.IrreduciblePolynomialQ, "poly", F.List(poly), engine);
    }

    // Resolve the Extension option (None / Automatic / All / explicit list / single algebraic
    // number) into an explicit list of generators, then split off the imaginary unit (which is
    // supported by Factor via the GaussianIntegers option) from the remaining algebraic generators
    // (which Factor does not currently honor and which we therefore handle via a root-based or
    // Trager-style reducibility test below).
    IAST extensionGenerators = F.CEmptyList;
    boolean gaussianFromExtension = false;
    IExpr extensionOption = options[0];
    if (extensionOption == S.Automatic) {
      extensionGenerators = AlgebraicNumberUtils.extractAlgebraicGenerators(poly);
    } else if (extensionOption == S.All) {
      return absolutelyIrreducible(poly, variables, engine);
    } else if (extensionOption.isList()) {
      extensionGenerators = (IAST) extensionOption;
    } else if (extensionOption != S.None) {
      // Single algebraic number, e.g. Extension -> Sqrt(3); treat as singleton list
      extensionGenerators = F.List(extensionOption);
    }
    if (extensionOption != S.Automatic) {
      final IASTAppendable explicit = F.ListAlloc(extensionGenerators.argSize());
      for (IExpr generator : extensionGenerators) {
        final IExpr number = explicitAlgebraicNumber(generator, engine);
        if (number.isNIL()) {
          // `1` is not an explicit algebraic number.
          return Errors.printMessage(S.IrreduciblePolynomialQ, "nalg", F.List(generator), engine);
        }
        explicit.append(number);
      }
      extensionGenerators = explicit;
    }
    if (extensionGenerators.argSize() > 0) {
      IASTAppendable nonI = F.ListAlloc(extensionGenerators.argSize());
      for (int i = 1; i <= extensionGenerators.argSize(); i++) {
        IExpr g = extensionGenerators.get(i);
        if (g.isImaginaryUnit()) {
          gaussianFromExtension = true;
        } else {
          nonI.append(g);
        }
      }
      extensionGenerators = nonI;
    }

    final boolean gaussian = gaussianFromExtension || options[1].isTrue();
    // the tests for an extension of the rationals don't hold for an extension of GF(p)
    final boolean characteristic0 = options[2].isZero();
    if (extensionGenerators.argSize() > 0 && characteristic0) {
      IASTAppendable generators = F.ListAlloc(extensionGenerators.argSize() + 1);
      generators.appendArgs(extensionGenerators);
      if (gaussian) {
        generators.append(F.CI);
      }
      IExpr irreducible = irreducibleOverField(poly, variables, generators, engine);
      if (irreducible.isPresent()) {
        return irreducible;
      }
      final IExpr explicitPoly = explicitCoefficients(poly, engine);
      if (!explicitPoly.equals(poly)) {
        irreducible = irreducibleOverField(explicitPoly, variables, generators, engine);
        if (irreducible.isPresent()) {
          return irreducible;
        }
      }
      irreducible = irreducibleWithConstants(explicitPoly, variables, generators, engine);
      if (irreducible.isPresent()) {
        return irreducible;
      }
      // the field is too large or a generator is of another form
      irreducible = irreducibleOverSquareRoots(poly, variables, generators, engine);
      if (irreducible.isPresent()) {
        return irreducible;
      }
    } else if (gaussian && characteristic0) {
      final IExpr irreducible =
          irreducibleWithConstants(poly, variables, F.List(F.CI), engine);
      if (irreducible.isPresent()) {
        return irreducible;
      }
    }

    // Root-based reducibility check for non-trivial Extension generators (univariate only). If any
    // root of poly lies in Q(generators [+ I]) then poly is reducible over the extension.
    if (extensionGenerators.argSize() > 0 && variables.argSize() == 1 && characteristic0) {
      IAST allGens;
      if (gaussianFromExtension) {
        IASTAppendable tmp = F.ListAlloc(extensionGenerators.argSize() + 1);
        tmp.appendArgs(extensionGenerators);
        tmp.append(S.I);
        allGens = tmp;
      } else {
        allGens = extensionGenerators;
      }
      IExpr variable = variables.arg1();
      IExpr solveResult = engine.evaluate(F.SolveDistinct(F.Equal(poly, F.C0), variable));
      if (solveResult.isList()) {
        IAST solutions = (IAST) solveResult;
        for (int i = 1; i <= solutions.argSize(); i++) {
          IExpr sol = solutions.get(i);
          if (sol.isList()) {
            IAST rules = (IAST) sol;
            for (int j = 1; j <= rules.argSize(); j++) {
              IExpr rule = rules.get(j);
              if (rule.isRule() && rule.first().equals(variable)) {
                IExpr root = rule.second();
                if (AlgebraicNumberUtils.isInExtension(root, allGens)) {
                  return S.False;
                }
              }
            }
          }
        }
      }
    }

    // Multivariate fallback for non-trivial Extension generators: Trager-style resultant test.
    // Substitute the single non-I generator alpha with a fresh symbol t whose minimal polynomial is
    // m(t). For increasing shifts s = 0, 1, ... compute R = Resultant_t(m(t), p[v -> v + s*t], t)
    // over the first variable v, until R is square-free. Then poly is irreducible over Q(alpha)
    // iff R has exactly one (non-constant) irreducible factor over Q.
    if (extensionGenerators.argSize() > 0 && variables.argSize() >= 2 && characteristic0
        && hasRepeatedFactor(poly, variables, engine)) {
      // the resultant test below needs a square-free polynomial: the norm of
      // (x+Sqrt(3)*y)^2 is never square-free, whatever the shift
      return S.False;
    }
    if (extensionGenerators.argSize() == 1 && variables.argSize() >= 2 && !gaussian
        && characteristic0) {
      IExpr alpha = extensionGenerators.arg1();
      ISymbol t = F.Dummy("$ipqT");
      IExpr m = engine.evaluate(F.binaryAST2(S.MinimalPolynomial, alpha, t));
      if (m.isPresent() && !m.isAST(S.MinimalPolynomial)) {
        IExpr pT = engine.evaluate(F.subst(poly, alpha, t));
        IExpr v = variables.arg1();
        final int maxShift = 5;
        for (int s = 0; s <= maxShift; s++) {
          IExpr pShifted = pT;
          if (s > 0) {
            pShifted = engine.evaluate(F.subst(pT, v, F.Plus(v, F.Times(F.ZZ(s), t))));
          }
          IExpr resultant = engine.evaluate(F.Resultant(m, pShifted, t));
          if (!resultant.isPresent() || resultant.isZero()) {
            continue;
          }
          IExpr factored = engine.evaluate(F.Factor(resultant));
          int[] info = analyzeFactored(factored, variables);
          int count = info[0];
          boolean squarefree = info[1] == 1;
          if (count < 0 || !squarefree) {
            // Factor could not decide or factorization not yet squarefree -> try a larger shift
            continue;
          }
          return count >= 2 ? S.False : S.True;
        }
      }
    }

    if (variables.argSize() == 1 && !gaussian && extensionGenerators.isEmpty()
        && options[1].isFalse() && characteristic0) {
      IExpr binomial = irreducibleBinomial(poly, variables.arg1(), engine);
      if (binomial.isPresent()) {
        return binomial;
      }
    }

    // Build the delegated Factor[...] call. Rewrite Extension -> Automatic / {..., I, ...} so that
    // the I component becomes GaussianIntegers -> True (which Factor supports) and pass through all
    // other options unchanged.
    IASTAppendable factorAST = F.ast(S.Factor);
    factorAST.append(poly);
    boolean gaussianOptionAlreadyPresent = false;
    for (int i = 2; i <= originalAST.argSize(); i++) {
      IExpr arg = originalAST.get(i);
      if (arg.isRule()) {
        IExpr lhs = arg.first();
        if (lhs == S.Extension) {
          // Drop the Extension rule; if we still need to pass I to Factor we add
          // GaussianIntegers -> True below.
          continue;
        }
        if (lhs == S.GaussianIntegers) {
          gaussianOptionAlreadyPresent = true;
          if (gaussianFromExtension) {
            factorAST.append(F.Rule(S.GaussianIntegers, S.True));
          } else {
            factorAST.append(arg);
          }
          continue;
        }
      }
      factorAST.append(arg);
    }
    if (gaussianFromExtension && !gaussianOptionAlreadyPresent) {
      factorAST.append(F.Rule(S.GaussianIntegers, S.True));
    }

    IExpr factored = engine.evaluate(factorAST);
    int[] info = analyzeFactored(factored, variables);
    if (info[0] < 0) {
      // Factor could not evaluate the polynomial (e.g., unsupported extension)
      return F.NIL;
    }
    // An irreducible polynomial should only have 1 non-constant square-free factor
    if (info[1] != 1 || info[0] != 1) {
      return S.False;
    }
    if (S.Exponent.of(engine, poly, variables).makeList()
        .exists(degree -> !degree.isInteger()
            || ((IInteger) degree).isGT(F.ZZ(UnivariateModularGCD.DENSE_DEGREE_LIMIT)))) {
      // a polynomial of this degree isn't factored, which says nothing about its factors
      return F.NIL;
    }
    if (extensionOption == S.None && characteristic0) {
      // without an extension the radicals in the coefficients are independent quantities
      final IExpr independent = independentRadicals(poly);
      if (!independent.equals(poly)) {
        info = analyzeFactored(
            engine.evaluate(
                F.binaryAST2(S.Factor, independent, F.Rule(S.GaussianIntegers, options[1]))),
            variables);
        return F.booleSymbol(info[0] < 0 || (info[0] == 1 && info[1] == 1));
      }
    }
    if (extensionGenerators.argSize() == 0 && (characteristic0 || !gaussian)) {
      return S.True;
    }
    if (!characteristic0) {
      return irreducibleOverFiniteField(poly, variables, extensionGenerators, gaussian, options[2],
          engine);
    }
    return staysIrreducible(poly, variables, extensionGenerators, gaussian, engine) ? S.True
        : F.NIL;
  }

  /**
   * Is the binomial <code>a*x^n+b</code> irreducible over the rationals? By the theorem of Vahlen
   * and Capelli <code>x^n-c</code> is reducible exactly if <code>c</code> is a <code>p</code>-th
   * power for a prime divisor <code>p</code> of <code>n</code>, or if <code>4</code> divides
   * <code>n</code> and <code>c == -4*d^4</code>. The degree <code>n</code> can have any size.
   *
   * @return {@link F#NIL} if <code>poly</code> is no such binomial
   */
  private static @AllowNIL IExpr irreducibleBinomial(IExpr poly, IExpr x, EvalEngine engine) {
    if (!poly.isPlus2() || !poly.first().isRational()) {
      return F.NIL;
    }
    IExpr power = poly.second();
    IExpr a = F.C1;
    if (power.isTimes2() && power.first().isRational()) {
      a = power.first();
      power = power.second();
    }
    if (!power.isPower() || !power.base().equals(x) || !power.exponent().isInteger()
        || !power.exponent().isPositive()) {
      return F.NIL;
    }
    final IInteger n = (IInteger) power.exponent();
    final IRational c = (IRational) engine.evaluate(F.Divide(F.Negate(poly.first()), a));
    final boolean fourDivides = n.mod(F.C4).isZero();
    if (c.isOne()) {
      return F.booleSymbol(n.isOne());
    }
    if (c.isMinusOne()) {
      // -1 is a p-th power for every odd p: irreducible only for a power of 2
      return F.booleSymbol(n.toBigNumerator().bitCount() == 1);
    }
    if (fourDivides && c.isNegative()) {
      if (isPerfectPower((IRational) engine.evaluate(F.Divide(c, F.CN4)), 4)) {
        return S.False;
      }
    }
    final long bits = Math.max(c.numerator().bitLength(), c.denominator().bitLength());
    for (int p = 2; p <= bits; p++) {
      if (n.mod(F.ZZ(p)).isZero() && isPerfectPower(c, p)) {
        // p doesn't need to be prime: a p-th power is a q-th power for the prime divisors q of p
        return S.False;
      }
    }
    return S.True;
  }

  /** Test if <code>c</code> is the <code>p</code>-th power of a rational number. */
  private static boolean isPerfectPower(IRational c, int p) {
    if (c.isNegative() && (p & 1) == 0) {
      return false;
    }
    return c.numerator().nthRoot(p).second().isTrue()
        && c.denominator().nthRoot(p).second().isTrue();
  }

  /**
   * Is <code>poly</code> irreducible over the algebraic numbers? Decided where a rule applies:
   * <ul>
   * <li>a polynomial which is reducible over the rationals or the Gaussian rationals is reducible
   * <li>a univariate polynomial, and a homogeneous one in two variables, which is a product of
   * linear forms, is irreducible only with degree <code>1</code>
   * <li>a polynomial of one monomial, <code>q(x^2*y^2)</code>, is reducible from degree
   * <code>2</code> of <code>q</code> on
   * <li>a polynomial of total degree <code>2</code> is reducible if the symmetric matrix of its
   * homogenized quadratic form has a rank of at most <code>2</code>
   * <li>a polynomial of degree <code>1</code> in one of its variables is irreducible if it is so
   * over the rationals: the content in that variable is the same over every field
   * <li>otherwise its irreducible factors over the algebraic numbers are counted, see
   * {@link AbsoluteFactors}
   * </ul>
   *
   * @return {@link S#True}, {@link S#False} or {@link F#NIL} if no rule applies
   */
  private @AllowNIL IExpr absolutelyIrreducible(IExpr poly, IAST variables, EvalEngine engine) {
    int[] overQ = analyzeFactored(engine.evaluate(F.Factor(poly)), variables);
    if (overQ[0] < 0) {
      return F.NIL;
    }
    if (overQ[0] != 1 || overQ[1] != 1) {
      return S.False;
    }
    int[] overQI =
        analyzeFactored(engine.evaluate(F.binaryAST2(S.Factor, poly, F.Rule(S.GaussianIntegers, S.True))),
            variables);
    if (overQI[0] >= 0 && (overQI[0] != 1 || overQI[1] != 1)) {
      return S.False;
    }
    final int n = variables.argSize();
    IExpr rules = engine.evaluate(F.CoefficientRules(poly, variables));
    if (!rules.isList() || ((IAST) rules).isEmpty()) {
      return F.NIL;
    }
    IAST monomials = (IAST) rules;
    long[][] exponents = new long[monomials.argSize()][n];
    long totalDegree = 0;
    boolean homogeneous = true;
    long firstDegree = -1;
    for (int i = 1; i <= monomials.argSize(); i++) {
      IExpr exponentList = monomials.get(i).first();
      long degree = 0;
      for (int j = 0; j < n; j++) {
        IExpr e = exponentList.getAt(j + 1);
        if (!e.isInteger()) {
          return F.NIL;
        }
        exponents[i - 1][j] = ((IInteger) e).toLong();
        degree += exponents[i - 1][j];
      }
      totalDegree = Math.max(totalDegree, degree);
      if (firstDegree < 0) {
        firstDegree = degree;
      } else if (degree != firstDegree) {
        homogeneous = false;
      }
    }
    if (n == 1 || (n == 2 && homogeneous)) {
      return totalDegree == 1 ? S.True : S.False;
    }
    if (singleMonomialPower(exponents) >= 2) {
      return S.False;
    }
    if (totalDegree == 2) {
      // the symmetric matrix of the quadratic form in the variables and a homogenizing one
      IASTAppendable matrix = F.ListAlloc(n + 1);
      for (int i = 0; i <= n; i++) {
        IASTAppendable row = F.ListAlloc(n + 1);
        for (int j = 0; j <= n; j++) {
          row.append(quadraticFormEntry(monomials, exponents, n, i, j));
        }
        matrix.append(row);
      }
      IExpr rank = engine.evaluate(F.MatrixRank(matrix));
      if (rank.isInteger()) {
        return ((IInteger) rank).toLong() <= 2 ? S.False : S.True;
      }
      return F.NIL;
    }
    for (int j = 0; j < n; j++) {
      long degree = 0;
      for (long[] e : exponents) {
        degree = Math.max(degree, e[j]);
      }
      if (degree == 1) {
        return S.True;
      }
    }
    if (n == 2 && newtonPolygonIndecomposable(exponents)) {
      return S.True;
    }
    final IExpr[] coefficients = new IExpr[monomials.argSize()];
    for (int i = 0; i < coefficients.length; i++) {
      coefficients[i] = monomials.get(i + 1).second();
    }
    final int count = AbsoluteFactors.count(exponents, coefficients, engine);
    return count == 0 ? F.NIL : F.booleSymbol(count == 1);
  }

  /**
   * Gao's criterion for a polynomial in two variables without a monomial factor: it is absolutely
   * irreducible if its Newton polygon is no Minkowski sum of two lattice polygons. That holds for a
   * segment without interior lattice points, like the one of <code>x^2+y^3</code>, and for a
   * triangle with a vertex <code>v0</code> whose differences <code>v1-v0, v2-v0</code> to the other
   * vertices have the coordinate gcd <code>1</code>.
   *
   * @param exponents the exponent vectors of the monomials
   */
  private static boolean newtonPolygonIndecomposable(long[][] exponents) {
    for (int j = 0; j < 2; j++) {
      long min = Long.MAX_VALUE;
      for (long[] e : exponents) {
        min = Math.min(min, e[j]);
      }
      if (min != 0) {
        // a monomial factor
        return false;
      }
    }
    long[][] points = exponents.clone();
    java.util.Arrays.sort(points,
        (a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
    // the convex hull by the monotone chain, without points inside of an edge
    List<long[]> hull = new ArrayList<>();
    for (int pass = 0; pass < 2; pass++) {
      final int start = hull.size();
      for (int k = 0; k < points.length; k++) {
        long[] point = points[pass == 0 ? k : points.length - 1 - k];
        while (hull.size() >= start + 2 && cross(hull.get(hull.size() - 2),
            hull.get(hull.size() - 1), point) <= 0) {
          hull.remove(hull.size() - 1);
        }
        hull.add(point);
      }
      hull.remove(hull.size() - 1);
    }
    if (hull.size() == 2) {
      return gcd(hull.get(1)[0] - hull.get(0)[0], hull.get(1)[1] - hull.get(0)[1]) == 1L;
    }
    if (hull.size() == 3) {
      for (int k = 0; k < 3; k++) {
        long[] v0 = hull.get(k);
        long[] v1 = hull.get((k + 1) % 3);
        long[] v2 = hull.get((k + 2) % 3);
        if (gcd(gcd(v1[0] - v0[0], v1[1] - v0[1]), gcd(v2[0] - v0[0], v2[1] - v0[1])) == 1L) {
          return true;
        }
      }
    }
    return false;
  }

  private static long cross(long[] o, long[] a, long[] b) {
    return (a[0] - o[0]) * (b[1] - o[1]) - (a[1] - o[1]) * (b[0] - o[0]);
  }

  private static long gcd(long a, long b) {
    return java.math.BigInteger.valueOf(a).gcd(java.math.BigInteger.valueOf(b)).longValue();
  }

  /**
   * The largest <code>k</code> with which every monomial is the <code>k</code>-th power of one
   * monomial <code>m</code> to some power, <code>poly = q(m)</code>, or <code>0</code> if there is
   * no such monomial.
   */
  private static long singleMonomialPower(long[][] exponents) {
    long[] base = null;
    long gcd = 0;
    for (long[] e : exponents) {
      long g = 0;
      for (long v : e) {
        g = java.math.BigInteger.valueOf(g).gcd(java.math.BigInteger.valueOf(v)).longValue();
      }
      if (g == 0) {
        // the constant term
        continue;
      }
      long[] direction = new long[e.length];
      for (int j = 0; j < e.length; j++) {
        direction[j] = e[j] / g;
      }
      if (base == null) {
        base = direction;
      } else if (!java.util.Arrays.equals(base, direction)) {
        return 0;
      }
      gcd = java.math.BigInteger.valueOf(gcd).gcd(java.math.BigInteger.valueOf(g)).longValue();
    }
    if (base == null) {
      return 0;
    }
    long maxPower = 0;
    for (long[] e : exponents) {
      for (int j = 0; j < e.length; j++) {
        if (base[j] != 0) {
          maxPower = Math.max(maxPower, e[j] / base[j]);
          break;
        }
      }
    }
    return maxPower;
  }

  /**
   * The entry <code>(i, j)</code> of the symmetric matrix of a quadratic polynomial homogenized
   * with the variable of index <code>n</code>: the coefficient of <code>x_i^2</code> on the
   * diagonal, half the coefficient of <code>x_i*x_j</code> beside it.
   */
  private static IExpr quadraticFormEntry(IAST monomials, long[][] exponents, int n, int i,
      int j) {
    for (int k = 0; k < exponents.length; k++) {
      long[] e = exponents[k];
      long degree = 0;
      for (long v : e) {
        degree += v;
      }
      // the exponents with the homogenizing variable at index n
      long[] full = new long[n + 1];
      System.arraycopy(e, 0, full, 0, n);
      full[n] = 2 - degree;
      boolean match;
      if (i == j) {
        match = full[i] == 2;
      } else {
        match = full[i] == 1 && full[j] == 1;
      }
      if (match) {
        IExpr coefficient = monomials.get(k + 1).second();
        return i == j ? coefficient : F.Times(F.C1D2, coefficient);
      }
    }
    return F.C0;
  }

  /**
   * Whether a polynomial with rational coefficients, irreducible over the rationals or the Gaussian
   * rationals, is so over the extension by the <code>generators</code>: the norm of a factor over
   * the extension is a power of the polynomial, so there is no proper factor if the degree in one
   * variable is coprime to the degree of the extension. That one is the product of the degrees of
   * the generators if these are pairwise coprime. Otherwise each further generator multiplies it by
   * a number not larger than its own degree.
   */
  private static boolean staysIrreducible(IExpr poly, IAST variables, IAST generators,
      boolean gaussian, EvalEngine engine) {
    if (!poly.isFree(e -> e.isComplex() || e.isComplexNumeric() || e.isAST(S.Root)
        || (e.isPower() && !e.exponent().isInteger()), false)) {
      return false;
    }
    final ISymbol t = F.Dummy("t");
    int largest = gaussian ? 2 : 1;
    // whether the degree of the extension is the product of the degrees
    boolean exact = true;
    final List<Integer> degrees = new ArrayList<>();
    if (gaussian) {
      degrees.add(2);
    }
    for (IExpr generator : generators) {
      IExpr m = engine.evaluate(F.binaryAST2(S.MinimalPolynomial, generator, t));
      final int degree =
          m.isPolynomial(t) ? engine.evaluate(F.Exponent(m, t)).toIntDefault(0) : 0;
      if (degree <= 0) {
        return false;
      }
      for (int other : degrees) {
        exact &= gcd(degree, other) == 1L;
      }
      degrees.add(degree);
      largest = Math.max(largest, degree);
    }
    for (IExpr variable : variables) {
      final int degree = engine.evaluate(F.Exponent(poly, variable)).toIntDefault(0);
      if (degree <= 0) {
        continue;
      }
      boolean coprime = true;
      if (exact) {
        for (int other : degrees) {
          coprime &= gcd(degree, other) == 1L;
        }
      }
      for (int p = 2; !exact && coprime && p <= Math.min(largest, degree); p++) {
        coprime = degree % p != 0;
      }
      if (coprime) {
        return true;
      }
    }
    return false;
  }

  /**
   * Whether a polynomial which is irreducible over <code>GF(p)</code> is so over the extension by
   * the images of the <code>generators</code>, the roots of their minimal polynomials modulo
   * <code>p</code>. The degree of that extension is the least common multiple of the degrees of one
   * irreducible factor of each minimal polynomial. A polynomial in one variable stays irreducible
   * exactly if its degree is coprime to it, one in more variables does so if the degree in one of
   * them is coprime to it.
   *
   * @return {@link F#NIL} if it isn't decided, also if it depends on the choice of the factors
   */
  private static @AllowNIL IExpr irreducibleOverFiniteField(IExpr poly, IAST variables,
      IAST generators, boolean gaussian, IExpr p, EvalEngine engine) {
    if (!p.isInteger() || !hasRationalCoefficients(poly, variables, engine)) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final IASTAppendable minimalPolynomials = F.ListAlloc(generators.argSize() + 1);
    for (IExpr generator : generators) {
      minimalPolynomials.append(engine.evaluate(F.binaryAST2(S.MinimalPolynomial, generator, t)));
    }
    if (gaussian) {
      minimalPolynomials.append(F.Plus(F.C1, F.Sqr(t)));
    }
    // the degrees of the irreducible factors for each generator
    final List<int[]> degrees = new ArrayList<>();
    for (IExpr m : minimalPolynomials) {
      if (!m.isPolynomial(t)) {
        return F.NIL;
      }
      final IExpr image = engine.evaluate(F.PolynomialMod(m, p));
      if (!engine.evaluate(F.Subtract(F.Exponent(m, t), F.Exponent(image, t))).isZero()) {
        // the generator is no integer at p
        return F.NIL;
      }
      final IExpr factors =
          engine.evaluate(F.binaryAST2(S.FactorList, image, F.Rule(S.Modulus, p)));
      if (!factors.isListOfLists()) {
        return F.NIL;
      }
      degrees.add(((IAST) factors).stream()
          .mapToInt(pair -> engine.evaluate(F.Exponent(pair.first(), t)).toIntDefault(0))
          .filter(d -> d > 0).toArray());
    }
    final IExpr image = engine.evaluate(F.PolynomialMod(poly, p));
    for (IExpr variable : variables) {
      final int degree = engine.evaluate(F.Exponent(image, variable)).toIntDefault(0);
      if (degree <= 0) {
        continue;
      }
      boolean coprime = true;
      for (int[] d : degrees) {
        coprime &= java.util.Arrays.stream(d).allMatch(k -> gcd(degree, k) == 1L);
        if (variables.argSize() == 1
            && java.util.Arrays.stream(d).noneMatch(k -> gcd(degree, k) == 1L)) {
          return S.False;
        }
      }
      if (coprime) {
        return S.True;
      }
    }
    return F.NIL;
  }

  /**
   * The number in radicals or as a <code>Root</code> object: <code>GoldenRatio</code> is
   * <code>(1+Sqrt(5))/2</code>, and <code>Cos(Pi/7)</code> is a <code>Root</code>.
   *
   * @return {@link F#NIL} if <code>number</code> isn't known to be an algebraic number
   */
  private static @AllowNIL IExpr explicitAlgebraicNumber(IExpr number, EvalEngine engine) {
    if (AlgebraicNumberUtils.isExplicitAlgebraicNumber(number)) {
      return number;
    }
    IExpr result = engine.evaluate(F.FunctionExpand(number));
    if (!AlgebraicNumberUtils.isExplicitAlgebraicNumber(result)) {
      result = engine.evalQuiet(F.RootReduce(number));
    }
    return AlgebraicNumberUtils.isExplicitAlgebraicNumber(result) ? result : F.NIL;
  }

  /** Write <code>GoldenRatio</code> and functions like <code>Cos(Pi/7)</code> explicitly. */
  private static IExpr explicitCoefficients(IExpr poly, EvalEngine engine) {
    final IExpr result = poly.replaceAll(x -> {
      if (x == S.GoldenRatio || (x.isAST1() && x.isTrigFunction() && !x.isFree(S.Pi)
          && x.isNumericFunction(true))) {
        return explicitAlgebraicNumber(x, engine);
      }
      return F.NIL;
    });
    return result.isPresent() ? engine.evaluate(result) : poly;
  }

  /**
   * Is <code>poly</code>, whose coefficients contain transcendental constants like <code>Pi</code>,
   * irreducible over the extension? The constants are independent of all algebraic numbers, so they
   * take the place of further variables, and a factor without one of the <code>variables</code> is
   * a unit. Different constant symbols count as independent of each other.
   *
   * @return {@link F#NIL} if there is no such constant or it isn't decided
   */
  private static @AllowNIL IExpr irreducibleWithConstants(IExpr poly, IAST variables,
      IAST generators, EvalEngine engine) {
    // the common denominator of the exponents of each constant
    final Map<IExpr, Integer> denominators = new HashMap<>();
    poly.replaceAll(x -> {
      final boolean isRoot = x.isPower() && x.exponent().isFraction();
      final IExpr constant = isRoot ? x.base() : x;
      if (isTranscendental(constant)) {
        final int q = isRoot ? ((IRational) x.exponent()).denominator().toIntDefault() : 1;
        if (q > 0) {
          denominators.merge(constant, q, (a, b) -> (int) (a / gcd(a, b) * b));
        }
      }
      return F.NIL;
    });
    if (denominators.isEmpty()
        || (denominators.size() > 1 && !denominators.keySet().stream().allMatch(IExpr::isSymbol))) {
      // Log(2) and Log(4) are not independent
      return F.NIL;
    }
    final Map<IExpr, ISymbol> symbols = new HashMap<>();
    denominators.keySet().forEach(constant -> symbols.put(constant, F.Dummy("$ipqC")));
    final IExpr replaced = poly.replaceAll(x -> {
      final boolean isRoot = x.isPower() && x.exponent().isFraction();
      final IExpr constant = isRoot ? x.base() : x;
      final ISymbol symbol = symbols.get(constant);
      if (symbol == null) {
        return F.NIL;
      }
      final IInteger q = F.ZZ(denominators.get(constant));
      return F.Power(symbol, isRoot ? ((IRational) x.exponent()).multiply(q) : q);
    }).orElse(poly);
    IExpr p = engine.evaluate(F.Numerator(F.Together(replaced)));
    final IASTAppendable all = F.ListAlloc(variables.argSize() + symbols.size());
    all.appendArgs(variables);
    symbols.values().forEach(all::append);
    if (!p.isPolynomial(all)) {
      return F.NIL;
    }
    // the factor without one of the variables
    final IExpr rules = engine.evaluate(F.CoefficientRules(p, variables));
    if (!rules.isList()) {
      return F.NIL;
    }
    final IAST coefficients = ((IAST) rules).map(rule -> rule.second(), 1);
    if (!coefficients.exists(c -> symbols.values().stream().allMatch(c::isFree))) {
      final IExpr content = engine.evalQuiet(coefficients.apply(S.PolynomialGCD));
      p = engine.evaluate(F.ExpandAll(F.Cancel(F.Divide(p, content))));
      if (!p.isPolynomial(all)) {
        return F.NIL;
      }
    }
    final IExpr primitive = p;
    final IAST occurring = all.select(v -> !primitive.isFree(v));
    final IExpr irreducible = irreducibleOverField(primitive, occurring, generators, engine);
    return irreducible.isPresent() ? irreducible
        : irreducibleOverSquareRoots(primitive, occurring, generators, engine);
  }

  /**
   * Whether <code>x</code> is a symbol of a constant which is taken as transcendental, or the value
   * of a logarithm, a trigonometric or a hyperbolic function at an algebraic number.
   */
  private static boolean isTranscendental(IExpr x) {
    if (x.isSymbol()) {
      return x == S.Pi || x == S.E || x == S.EulerGamma || x == S.Catalan || x == S.Glaisher
          || x == S.Khinchin;
    }
    return x.isAST1() && (x.isLog() || x.isTrigFunction() || x.isHyperbolicFunction())
        && AlgebraicNumberUtils.isExplicitAlgebraicNumber(x.first());
  }

  /**
   * Replace the radicals of <code>poly</code> by symbols, a radical of a rational number by a
   * product with one symbol for each prime number: <code>Sqrt(21)</code> is
   * <code>r3*r7</code>, if <code>r3</code> stands for <code>Sqrt(3)</code>.
   */
  private static IExpr independentRadicals(IExpr poly) {
    // the common denominator of the exponents of each base
    final Map<IExpr, Integer> denominators = new HashMap<>();
    final Map<IExpr, ISymbol> symbols = new HashMap<>();
    forEachRadical(poly, (base, exponent) -> {
      final int q = exponent.denominator().toIntDefault();
      if (q > 0) {
        denominators.merge(base, q, (a, b) -> (int) (a / gcd(a, b) * b));
      }
      return F.NIL;
    });
    if (denominators.isEmpty()) {
      return poly;
    }
    return forEachRadical(poly, (base, exponent) -> {
      final Integer q = denominators.get(base);
      if (q == null) {
        return F.NIL;
      }
      final ISymbol symbol = symbols.computeIfAbsent(base, b -> F.Dummy("$ipqR"));
      return F.Power(symbol, exponent.multiply(F.ZZ(q)));
    });
  }

  /**
   * Call <code>replacement</code> for <code>base^exponent</code> of each radical of the prime
   * numbers of a rational radicand, or of the radicand itself if it isn't a positive rational
   * number, and put the product of the results in the place of the radical if there is a result for
   * each of them.
   */
  private static IExpr forEachRadical(IExpr poly,
      BiFunction<IExpr, IRational, IExpr> replacement) {
    return poly.replaceAll(x -> {
      if (!x.isPower() || !x.exponent().isFraction() || !x.base().isNumericFunction(true)) {
        return F.NIL;
      }
      final IRational exponent = (IRational) x.exponent();
      if (!x.base().isRational() || !x.base().isPositive()) {
        return replacement.apply(x.base(), exponent);
      }
      final IAST primes = ((IRational) x.base()).factorInteger();
      final IASTAppendable product = F.TimesAlloc(primes.argSize());
      boolean complete = true;
      for (IExpr pair : primes) {
        final IRational e = exponent.multiply((IRational) pair.second());
        final IExpr radical =
            e.isInteger() ? F.Power(pair.first(), e) : replacement.apply(pair.first(), e);
        if (radical.isNIL()) {
          // the other primes are handed over nevertheless
          complete = false;
        } else {
          product.append(radical);
        }
      }
      return complete ? product : F.NIL;
    }).orElse(poly);
  }

  /** The most square roots for which the quadratic subfields are tried. */
  private static final int MAX_SQUARE_ROOTS = 7;

  /**
   * Is <code>poly</code> with rational coefficients irreducible over an extension by square roots
   * of rational numbers? The Galois group of that field permutes the factors of a polynomial which
   * is irreducible over the rationals. It is an elementary abelian 2-group, so the subgroup which
   * fixes a proper factor lies in a subgroup of index 2: the polynomial is reducible exactly if it
   * is so over one of the quadratic subfields, which the products of the square roots generate.
   *
   * @return {@link F#NIL} if a generator or the polynomial is of another form
   */
  private static @AllowNIL IExpr irreducibleOverSquareRoots(IExpr poly, IAST variables,
      IAST generators, EvalEngine engine) {
    final int n = generators.argSize();
    if (n > MAX_SQUARE_ROOTS || !hasRationalCoefficients(poly, variables, engine)) {
      return F.NIL;
    }
    for (IExpr generator : generators) {
      if (!engine.evaluate(F.Sqr(generator)).isRational()) {
        return F.NIL;
      }
    }
    boolean decided = true;
    boolean extended = false;
    for (int subset = 1; subset < 1 << n; subset++) {
      engine.checkTimeLimit();
      final IASTAppendable product = F.TimesAlloc(n);
      for (int i = 0; i < n; i++) {
        if ((subset >> i & 1) == 1) {
          product.append(generators.get(i + 1));
        }
      }
      final IExpr root = engine.evaluate(product);
      if (root.isRational()) {
        continue;
      }
      extended = true;
      final IExpr irreducible = irreducibleOverField(poly, variables, F.List(root), engine);
      if (irreducible.isFalse()) {
        return S.False;
      }
      decided &= irreducible.isTrue();
    }
    return extended && decided ? S.True : F.NIL;
  }

  private static boolean hasRationalCoefficients(IExpr poly, IAST variables, EvalEngine engine) {
    final IExpr rules = engine.evaluate(F.CoefficientRules(poly, variables));
    return rules.isList() && ((IAST) rules).forAll(rule -> rule.second().isRational());
  }

  /**
   * Is <code>poly</code> irreducible over the field which the <code>generators</code> and its
   * coefficients generate?
   *
   * @return {@link F#NIL} if the polynomial can't be factored over this field
   */
  private static @AllowNIL IExpr irreducibleOverField(IExpr poly, IAST variables, IAST generators,
      EvalEngine engine) {
    try {
      final JASIExpr jas = new JASIExpr(variables.asArgsList(), true);
      final GenPolynomial<IExpr> p = jas.expr2IExprJAS(
          new ExprPolynomialRing(variables).create(F.evalExpandAll(poly, engine)));
      final TreeSet<IExpr> atoms = NumberFieldFactor.atoms(p, generators);
      if (atoms != null && !atoms.isEmpty()) {
        final IASTAppendable field = F.ListAlloc(generators.argSize() + p.length());
        field.appendArgs(generators);
        for (IExpr coefficient : p.getMap().values()) {
          if (!coefficient.isRational()) {
            field.append(coefficient);
          }
        }
        final NumberFieldFactor.Factorization factorization =
            NumberFieldFactor.factor(p, atoms, field, engine);
        if (factorization != null) {
          return F.booleSymbol(
              factorization.factors.size() == 1 && factorization.exponents.get(0) == 1L);
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
    }
    return F.NIL;
  }

  /**
   * Test if the discriminant of <code>poly</code> with respect to one of its variables of degree
   * at least <code>2</code> vanishes identically. Then <code>poly</code> has a repeated factor over
   * the field of its coefficients and is reducible.
   */
  private static boolean hasRepeatedFactor(IExpr poly, IAST variables, EvalEngine engine) {
    for (int i = 1; i <= variables.argSize(); i++) {
      IExpr variable = variables.get(i);
      IExpr degree = engine.evaluate(F.Exponent(poly, variable));
      if (degree.isInteger() && ((IInteger) degree).isGT(F.C1)) {
        IExpr discriminant =
            engine.evalQuiet(F.Expand(F.Discriminant(poly, variable)));
        return discriminant.isZero();
      }
    }
    return false;
  }

  /**
   * Checks if the given factor expression contains any of the polynomial variables.
   *
   * @param expr the factor expression to check
   * @param variables the list of variables present in the original polynomial
   * @return true if the expression depends on any variable, false otherwise
   */
  private boolean hasVariables(IExpr expr, IAST variables) {
    for (int i = 1; i <= variables.argSize(); i++) {
      if (!expr.isFree(variables.get(i))) {
        return true;
      }
    }
    return false;
  }

  /**
   * Inspect a {@code Factor}-result expression and return a two-element {@code int[]}:
   * <ul>
   * <li>index {@code 0}: the number of distinct non-constant irreducible factors, or {@code -1}
   * when {@code Factor} returned its input unchanged;</li>
   * <li>index {@code 1}: {@code 1} when the factorization is square-free (no factor with integer
   * exponent &ge; 2), {@code 0} otherwise.</li>
   * </ul>
   */
  private int[] analyzeFactored(IExpr factored, IAST variables) {
    int count = 0;
    boolean squarefree = true;
    if (factored.isAST()) {
      IAST astFactored = (IAST) factored;
      IExpr head = astFactored.head();
      if (head.isBuiltInSymbol()) {
        int id = ((IBuiltInSymbol) head).ordinal();
        if (id == ID.Factor) {
          return new int[] {-1, 1};
        }
        if (id == ID.Times) {
          for (int i = 1; i <= astFactored.argSize(); i++) {
            IExpr arg = astFactored.get(i);
            if (hasVariables(arg, variables)) {
              if (arg.isPower()) {
                IExpr exp = arg.getAt(2);
                if (exp.isInteger() && !exp.isOne()) {
                  squarefree = false;
                }
              }
              count++;
            }
          }
          return new int[] {count, squarefree ? 1 : 0};
        }
        if (id == ID.Power) {
          IExpr base = astFactored.getAt(1);
          IExpr exp = astFactored.getAt(2);
          if (hasVariables(base, variables)) {
            if (exp.isInteger() && !exp.isOne()) {
              squarefree = false;
            }
            count = 1;
          }
          return new int[] {count, squarefree ? 1 : 0};
        }
      }
    }
    if (hasVariables(factored, variables)) {
      count = 1;
    }
    return new int[] {count, 1};
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.LISTABLE);
    // Set default options: Extension -> None, GaussianIntegers -> False, Modulus -> 0
    setOptions(newSymbol, new IBuiltInSymbol[] {S.Extension, S.GaussianIntegers, S.Modulus},
        new IExpr[] {S.None, S.False, F.C0});
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

}
