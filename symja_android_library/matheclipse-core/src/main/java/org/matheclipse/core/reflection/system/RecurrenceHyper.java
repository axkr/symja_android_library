package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.basic.MachineProfile;
import org.matheclipse.core.convert.JASConvert;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.exception.JASConversionException;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.interfaces.IFraction;
import edu.jas.arith.BigRational;
import edu.jas.poly.AlgebraicNumber;
import edu.jas.poly.AlgebraicNumberRing;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.poly.GenPolynomialRing;
import edu.jas.poly.Monomial;
import edu.jas.ufd.Quotient;
import edu.jas.ufd.QuotientRing;
import edu.jas.structure.RingElem;

/**
 * Petkov&scaron;ek's algorithm Hyper: the hypergeometric solutions <code>y(n)</code>, whose ratio
 * <code>y(n+1)/y(n)</code> is a rational function of <code>n</code>, of a linear recurrence
 * <code>Sum(p_i(n)*y(n+i), {i, 0, d}) == 0</code> with polynomial coefficients.
 *
 * <p>
 * The ratio of a hypergeometric solution can be written as
 * <code>Z*A(n)/B(n)*C(n+1)/C(n)</code> with a monic factor <code>A(n)</code> of
 * <code>p_0(n)</code>, a monic factor <code>B(n)</code> of <code>p_d(n-d+1)</code>, a constant
 * <code>Z</code> and a polynomial <code>C(n)</code>. For a pair <code>A</code>, <code>B</code> the
 * polynomials
 * <code>P_i(n) = p_i(n)*Product(A(n+j), {j, 0, i-1})*Product(B(n+j), {j, i, d-1})</code> must
 * satisfy <code>Sum(Z^i*P_i(n)*C(n+i), {i, 0, d}) == 0</code>, so <code>Z</code> is a root of
 * <code>Sum(alpha_i*Z^i, {i, 0, d})</code>, where <code>alpha_i</code> is the coefficient of
 * <code>n^m</code> in <code>P_i(n)</code> and <code>m</code> is their highest degree, and
 * <code>C</code> is a polynomial solution of that equation.
 *
 * <p>
 * Only the factors <code>A</code>, <code>B</code> which are products of the linear factors of
 * <code>p_0</code> and <code>p_d</code> are tried, and only the roots <code>Z</code> which are the
 * roots of linear factors.
 */
final class RecurrenceHyper {

  /**
   * The hypergeometric solutions <code>C(n)*T(n)</code> for the hypergeometric term
   * <code>T(n)</code> with <code>T(n+1)/T(n) == ratio</code> and the polynomials <code>C(n)</code>
   * spanned by <code>polynomials</code>.
   */
  static final class Solutions {
    final IExpr ratio;
    final List<IExpr> polynomials;

    Solutions(IExpr ratio, List<IExpr> polynomials) {
      this.ratio = ratio;
      this.polynomials = polynomials;
    }
  }

  /** The largest number of pairs of factors <code>A</code>, <code>B</code>. */
  private static final int MAX_PAIRS = 1024;

  /** The largest degree of a polynomial solution <code>C</code>. */
  private static final int MAX_DEGREE = 12;

  /** The time limit of a call of <code>Factor</code>. */
  private static final long FACTOR_MILLIS = 1_000L;

  private final ISymbol n;
  private final EvalEngine engine;

  private RecurrenceHyper(ISymbol n, EvalEngine engine) {
    this.n = n;
    this.engine = engine;
  }

  /**
   * The hypergeometric solutions of <code>Sum(p[i]*y(n+i), {i, 0, d}) == 0</code>.
   *
   * @param p the polynomial coefficients; the first and the last one must not be zero
   * @return <code>null</code> if there are too many pairs of factors to try
   */
  static List<Solutions> solve(IExpr[] p, ISymbol n, EvalEngine engine) {
    return new RecurrenceHyper(n, engine).solutions(p);
  }

  private List<Solutions> solutions(IExpr[] p) {
    int d = p.length - 1;
    if (d < 1 || p[0].isZero() || p[d].isZero()) {
      return null;
    }
    Map<IExpr, Integer> lower = linearRoots(p[0]);
    Map<IExpr, Integer> upper =
        linearRoots(engine.evaluate(F.xreplace(p[d], n, F.Plus(n, F.ZZ(1 - d)))));
    if (lower == null || upper == null) {
      return null;
    }
    List<List<IExpr>> factorsA = monicFactors(lower);
    List<List<IExpr>> factorsB = monicFactors(upper);
    if ((long) factorsA.size() * factorsB.size() > MAX_PAIRS) {
      return null;
    }
    List<Solutions> result = new ArrayList<>();
    for (List<IExpr> rootsA : factorsA) {
      for (List<IExpr> rootsB : factorsB) {
        engine.checkTimeLimit();
        pair(p, rootsA, rootsB, result);
      }
    }
    return result;
  }

  /** Append the solutions for the factors with the roots <code>-alpha</code>. */
  private void pair(IExpr[] p, List<IExpr> rootsA, List<IExpr> rootsB, List<Solutions> result) {
    int d = p.length - 1;
    IExpr[] products = new IExpr[d + 1];
    int degree = -1;
    for (int i = 0; i <= d; i++) {
      IASTAppendable product = F.TimesAlloc(d + 2);
      product.append(p[i]);
      for (int j = 0; j < i; j++) {
        product.append(linearProduct(rootsA, j));
      }
      for (int j = i; j < d; j++) {
        product.append(linearProduct(rootsB, j));
      }
      products[i] = engine.evaluate(F.Expand(product));
      degree = Math.max(degree, Sum.degreeOf(products[i], n, engine));
    }
    if (degree < 0) {
      return;
    }
    ISymbol z = F.Dummy("hypZ");
    IASTAppendable zPolynomial = F.PlusAlloc(d + 1);
    for (int i = 0; i <= d; i++) {
      zPolynomial.append(
          F.Times(F.Coefficient(products[i], n, F.ZZ(degree)), F.Power(z, F.ZZ(i))));
    }
    List<IExpr> zValues = zRoots(engine.evaluate(F.Expand(zPolynomial)), z);
    if (zValues == null) {
      return;
    }
    Map<IExpr, List<IExpr>> solved = new LinkedHashMap<>();
    for (IExpr zValue : zValues) {
      if (zValue.isZero()) {
        continue;
      }
      // the solutions for the conjugate root are the conjugates, the recurrence has coefficients
      // free of the square root
      IExpr radicand = singleRadicand(zValue);
      List<IExpr> polynomials = null;
      if (radicand != null && radicand != NO_RADICAND) {
        List<IExpr> conjugateSolutions =
            solved.get(engine.evaluate(conjugate(zValue, radicand)));
        if (conjugateSolutions != null) {
          polynomials = new ArrayList<>(conjugateSolutions.size());
          for (IExpr polynomial : conjugateSolutions) {
            polynomials.add(engine.evaluate(conjugate(polynomial, radicand)));
          }
        }
      }
      if (polynomials == null && radicand != null && radicand != NO_RADICAND) {
        polynomials = fieldPolynomialSolutions(products, zValue, radicand);
      }
      if (polynomials == null) {
        IExpr[] q = new IExpr[d + 1];
        for (int i = 0; i <= d; i++) {
          q[i] = engine.evaluate(F.Expand(F.Times(F.Power(zValue, F.ZZ(i)), products[i])));
        }
        polynomials = polynomialSolutions(q);
      }
      solved.put(zValue, polynomials);
      if (!polynomials.isEmpty()) {
        IExpr ratio = engine.evaluate(F.Times(zValue, linearProduct(rootsA, 0),
            F.Power(linearProduct(rootsB, 0), F.CN1)));
        result.add(new Solutions(ratio, polynomials));
      }
    }
  }

  /**
   * The factors of <code>poly</code> which depend on <code>var</code> with their multiplicities,
   * see {@link Sum#factorPowers(IExpr, ISymbol, long, EvalEngine)}.
   *
   * @return <code>null</code> if <code>Factor</code> doesn't finish in time
   */
  private List<Map.Entry<IExpr, Integer>> factorPowers(IExpr poly, ISymbol var) {
    if (poly.isFree(var, true)) {
      return new ArrayList<>();
    }
    return Sum.factorPowers(poly, var, MachineProfile.millis(FACTOR_MILLIS), engine);
  }

  /**
   * The coefficients <code>{c0, c1}</code> of <code>base == c0+c1*var</code> with
   * <code>c1 != 0</code> free of <code>var</code>.
   *
   * @return <code>null</code> if <code>base</code> isn't linear in <code>var</code>
   */
  private static IExpr[] linearCoefficients(IExpr base, ISymbol var) {
    IExpr[] linear = base.linear(var);
    if (linear == null || linear[1].isZero() || !linear[1].isFree(var, true)) {
      return null;
    }
    return linear;
  }

  /**
   * The roots of <code>poly</code> in <code>var</code>: those of its linear factors, and both roots
   * of each quadratic factor whose coefficients are rational numbers or rational functions of the
   * parameters, like <code>(1+Sqrt(5))/2</code> and <code>(1-Sqrt(5))/2</code> for
   * <code>var^2-var-1</code> or <code>(1+Sqrt(1+4*a))/2</code> for <code>var^2-var-a</code>.
   *
   * @return <code>null</code> if <code>Factor</code> doesn't finish in time
   */
  private List<IExpr> zRoots(IExpr poly, ISymbol var) {
    List<IExpr> result = new ArrayList<>();
    List<Map.Entry<IExpr, Integer>> factors = factorPowers(poly, var);
    if (factors == null) {
      return null;
    }
    for (Map.Entry<IExpr, Integer> entry : factors) {
      IExpr base = entry.getKey();
      IExpr[] linear = linearCoefficients(base, var);
      if (linear != null) {
        result.add(engine.evaluate(F.Together(F.Negate(F.Divide(linear[0], linear[1])))));
        continue;
      }
      if (Sum.degreeOf(base, var, engine) != 2) {
        continue;
      }
      IExpr a = engine.evaluate(F.Coefficient(base, var, F.C2));
      IExpr b = engine.evaluate(F.Coefficient(base, var, F.C1));
      IExpr c = engine.evaluate(F.Coefficient(base, var, F.C0));
      // rational coefficients or rational functions of the parameters, without radicals
      if (!isRadicalFree(a) || !isRadicalFree(b) || !isRadicalFree(c)) {
        continue;
      }
      IExpr root = F.Sqrt(engine.evaluate(F.Together(F.Subtract(F.Sqr(b), F.Times(F.C4, a, c)))));
      for (IExpr sign : new IExpr[] {F.C1, F.CN1}) {
        result.add(engine.evaluate(F.Expand(
            F.Divide(F.Plus(F.Negate(b), F.Times(sign, root)), F.Times(F.C2, a)))));
      }
    }
    return result;
  }

  /** Whether <code>x</code> has no power with a non-integer exponent and no complex number. */
  private static boolean isRadicalFree(IExpr x) {
    return x.isFree(y -> (y.isPower() && !y.exponent().isInteger()) || y.isComplex()
        || y.isComplexNumeric(), false);
  }

  /**
   * {@link #polynomialSolutions(IExpr[])} for <code>q[i] = Z^i*products[i]</code> with a root
   * <code>Z</code> which has the square root <code>Sqrt(d)</code>, computed in the
   * {@link EntryField} of the parameters and of <code>Sqrt(d)</code>: the <code>q[i]</code> and
   * <code>r_j</code> are polynomials in <code>n</code> over that field, the degree bound is the
   * largest nonnegative integer root of the indicial polynomial up to {@link #MAX_DEGREE}, and the
   * linear system for the coefficients of <code>C(n)</code> is solved there too. Expanding the
   * powers of the radicals as expressions takes much longer.
   *
   * @return <code>null</code> if the products or <code>Z</code> can't be converted
   */
  @SuppressWarnings({"rawtypes", "unchecked"})
  private List<IExpr> fieldPolynomialSolutions(IExpr[] products, IExpr zValue, IExpr d) {
    try {
      int order = products.length - 1;
      ISymbol t = F.Dummy("hypRoot");
      IASTAppendable all = F.ListAlloc(order + 2);
      for (IExpr product : products) {
        all.append(product);
      }
      all.append(replaceRadical(zValue, d, t, engine));
      all.append(d);
      IASTAppendable base = F.ListAlloc();
      for (IExpr v : new VariablesSet(all).getVarList()) {
        if (!v.equals(n) && !v.equals(t)) {
          base.append(v);
        }
      }
      EntryField field = new EntryField(base, d, t, engine);
      edu.jas.structure.RingFactory coefficients =
          field.algebraic != null ? field.algebraic : field.quotients;
      GenPolynomialRing nRing = new GenPolynomialRing(coefficients, 1);
      // the products, polynomials in n and the parameters, over the field
      IASTAppendable variables = F.ListAlloc(field.symbols.size() + 1);
      variables.append(n);
      for (IExpr symbol : field.symbols) {
        variables.append(symbol);
      }
      JASConvert<BigRational> jas = new JASConvert<>(variables, BigRational.ZERO);
      int nIndex = variableIndex(jas, n);
      int[] symbolIndex = new int[field.symbols.argSize()];
      int[] symbolTarget = new int[field.symbols.argSize()];
      for (int r = 0; r < symbolIndex.length; r++) {
        symbolIndex[r] = variableIndex(jas, field.symbols.get(r + 1));
        symbolTarget[r] = variableIndex(field.jas, field.symbols.get(r + 1));
      }
      RingElem z = field.fromExpr(zValue);
      GenPolynomial[] q = new GenPolynomial[order + 1];
      RingElem power = field.one();
      for (int i = 0; i <= order; i++) {
        // a polynomial in n whose coefficients can have denominators in the parameters
        IExpr fraction = engine.evaluate(F.Together(products[i]));
        IExpr denominator = engine.evaluate(F.Denominator(fraction));
        if (!denominator.isFree(n, true)) {
          return null;
        }
        GenPolynomial<BigRational> product =
            jas.expr2JAS(engine.evaluate(F.Numerator(fraction)), false);
        if (product == null) {
          return null;
        }
        RingElem inverseDenominator = (RingElem) field.fromExpr(denominator).inverse();
        GenPolynomial qi = nRing.getZERO();
        for (Monomial<BigRational> monomial : product) {
          ExpVector e = monomial.exponent();
          ExpVector fieldExponent = ExpVector.create(field.ring.nvar);
          for (int r = 0; r < symbolIndex.length; r++) {
            long exponent = e.getVal(symbolIndex[r]);
            if (exponent != 0) {
              fieldExponent = fieldExponent
                  .sum(ExpVector.create(field.ring.nvar, symbolTarget[r], exponent));
            }
          }
          RingElem c = field.fromPolynomial(
              field.ring.getZERO().sum(monomial.coefficient(), fieldExponent));
          qi = qi.sum(c, ExpVector.create(1, 0, e.getVal(nIndex)));
        }
        q[i] = qi.multiply((RingElem) power.multiply(inverseDenominator));
        power = (RingElem) power.multiply(z);
      }
      // the coefficients r_j of the operator in powers of the forward difference
      int b = Integer.MIN_VALUE;
      RingElem[] leading = new RingElem[order + 1];
      int[] degrees = new int[order + 1];
      for (int j = 0; j <= order; j++) {
        GenPolynomial rj = nRing.getZERO();
        for (int i = j; i <= order; i++) {
          rj = rj.sum(q[i].multiply(field.constant(binomial(i, j))));
        }
        degrees[j] = rj.isZERO() ? Integer.MIN_VALUE : (int) rj.degree(0);
        if (degrees[j] != Integer.MIN_VALUE) {
          leading[j] = (RingElem) rj.leadingBaseCoefficient();
          b = Math.max(b, degrees[j] - j);
        }
      }
      if (b == Integer.MIN_VALUE) {
        return List.of();
      }
      // the largest nonnegative integer root of Sum(lc(r_j)*x*(x-1)*...*(x-j+1))
      int maxDegree = -1;
      for (int m = MAX_DEGREE; m >= 0 && maxDegree < 0; m--) {
        RingElem value = field.zero();
        for (int j = 0; j <= order; j++) {
          if (degrees[j] != Integer.MIN_VALUE && degrees[j] - j == b) {
            long falling = 1;
            for (int u = 0; u < j; u++) {
              falling *= m - u;
            }
            value = (RingElem) value.sum((RingElem) leading[j].multiply(field.constant(falling)));
          }
        }
        if (value.isZERO()) {
          maxDegree = m;
        }
      }
      if (maxDegree < 0) {
        return List.of();
      }
      // the coefficients of n^row in Sum(q[i]*(n+i)^k) for the columns k
      GenPolynomial[] columns = new GenPolynomial[maxDegree + 1];
      int rows = 0;
      for (int k = 0; k <= maxDegree; k++) {
        engine.checkTimeLimit();
        GenPolynomial sum = nRing.getZERO();
        for (int i = 0; i <= order; i++) {
          GenPolynomial shifted =
              nRing.univariate(0).sum(nRing.getONE().multiply(field.constant(i)));
          GenPolynomial shiftedPower = nRing.getONE();
          for (int u = 0; u < k; u++) {
            shiftedPower = shiftedPower.multiply(shifted);
          }
          sum = sum.sum(q[i].multiply(shiftedPower));
        }
        columns[k] = sum;
        if (!sum.isZERO()) {
          rows = Math.max(rows, (int) sum.degree(0) + 1);
        }
      }
      RingElem[][] matrix = new RingElem[rows][maxDegree + 1];
      for (int row = 0; row < rows; row++) {
        for (int k = 0; k <= maxDegree; k++) {
          matrix[row][k] = (RingElem) columns[k].coefficient(ExpVector.create(1, 0, row));
        }
      }
      List<IExpr> result = new ArrayList<>();
      for (RingElem[] vector : fieldNullSpace(matrix, maxDegree + 1, field, engine)) {
        IASTAppendable polynomial = F.PlusAlloc(vector.length);
        for (int k = 0; k < vector.length; k++) {
          if (!vector[k].isZERO()) {
            polynomial.append(F.Times(field.toExpr(vector[k]), F.Power(n, F.ZZ(k))));
          }
        }
        result.add(engine.evaluate(F.Together(polynomial.oneIdentity0())));
      }
      return result;
    } catch (JASConversionException | ArithmeticException | ClassCastException
        | IllegalArgumentException e) {
      return null;
    }
  }

  /** <code>Binomial(i, j)</code> for small integers. */
  private static long binomial(int i, int j) {
    long result = 1;
    for (int u = 0; u < j; u++) {
      result = result * (i - u) / (u + 1);
    }
    return result;
  }

  /**
   * A basis of the polynomial solutions <code>C(n)</code> of
   * <code>Sum(q[i]*C(n+i), {i, 0, d}) == 0</code>. The degree of a solution is a nonnegative
   * integer root of the indicial polynomial <code>Sum(lc(r_j)*x*(x-1)*...*(x-j+1))</code> over the
   * <code>j</code> with the largest <code>deg(r_j)-j</code>, where
   * <code>r_j = Sum(Binomial(i,j)*q[i], {i, j, d})</code> are the coefficients of the operator in
   * powers of the forward difference.
   */
  private List<IExpr> polynomialSolutions(IExpr[] q) {
    int d = q.length - 1;
    IExpr[] r = new IExpr[d + 1];
    int b = Integer.MIN_VALUE;
    int[] degrees = new int[d + 1];
    for (int j = 0; j <= d; j++) {
      IASTAppendable sum = F.PlusAlloc(d + 1);
      for (int i = j; i <= d; i++) {
        sum.append(F.Times(F.Binomial(F.ZZ(i), F.ZZ(j)), q[i]));
      }
      r[j] = engine.evaluate(F.Expand(sum));
      degrees[j] = r[j].isZero() ? Integer.MIN_VALUE : Sum.degreeOf(r[j], n, engine);
      if (degrees[j] != Integer.MIN_VALUE) {
        if (degrees[j] < 0) {
          return List.of();
        }
        b = Math.max(b, degrees[j] - j);
      }
    }
    if (b == Integer.MIN_VALUE) {
      return List.of();
    }
    ISymbol x = F.Dummy("hypX");
    IASTAppendable indicial = F.PlusAlloc(d + 1);
    for (int j = 0; j <= d; j++) {
      if (degrees[j] != Integer.MIN_VALUE && degrees[j] - j == b) {
        IASTAppendable term = F.TimesAlloc(j + 1);
        term.append(F.Coefficient(r[j], n, F.ZZ(degrees[j])));
        for (int t = 0; t < j; t++) {
          term.append(F.Subtract(x, F.ZZ(t)));
        }
        indicial.append(term);
      }
    }
    IExpr indicialPolynomial = engine.evaluate(F.Expand(indicial));
    Map<IExpr, Integer> roots = null;
    IExpr radicand = singleRadicand(indicialPolynomial);
    if (radicand != null && Sum.degreeOf(indicialPolynomial, x, engine) == 1) {
      // the root of c1*x+c0 with radicals in c0, c1, exactly; Factor of it is slow
      IExpr root = canonicalForm(F.Divide(F.Coefficient(indicialPolynomial, x, F.C0),
          F.Coefficient(indicialPolynomial, x, F.C1)), engine);
      if (root.isPresent()) {
        roots = new LinkedHashMap<>();
        roots.put(root, 1);
      }
    }
    if (roots == null) {
      roots = linearRoots(indicialPolynomial, x);
    }
    if (roots == null) {
      return List.of();
    }
    int maxDegree = -1;
    for (IExpr root : roots.keySet()) {
      int value = engine.evaluate(F.Negate(root)).toIntDefault();
      if (value != Integer.MIN_VALUE && value >= 0) {
        maxDegree = Math.max(maxDegree, value);
      }
    }
    if (maxDegree < 0 || maxDegree > MAX_DEGREE) {
      return List.of();
    }
    ISymbol[] c = new ISymbol[maxDegree + 1];
    IASTAppendable polynomial = F.PlusAlloc(maxDegree + 1);
    for (int i = 0; i <= maxDegree; i++) {
      c[i] = F.Dummy("hypC$" + i);
      polynomial.append(F.Times(c[i], F.Power(n, F.ZZ(i))));
    }
    IASTAppendable equation = F.PlusAlloc(d + 1);
    for (int i = 0; i <= d; i++) {
      equation.append(F.Times(q[i], F.xreplace(polynomial, n, F.Plus(n, F.ZZ(i)))));
    }
    IExpr expanded = engine.evaluate(F.Expand(equation));
    List<IExpr[]> basis = linearNullSpace(expanded, n, List.of(c), engine);
    if (basis == null) {
      IExpr coefficients = engine.evaluate(F.CoefficientList(expanded, n));
      if (!coefficients.isList()) {
        return List.of();
      }
      List<IExpr[]> rows = new ArrayList<>();
      for (IExpr row : (IAST) coefficients) {
        IExpr[] entries = new IExpr[c.length];
        for (int j = 0; j < c.length; j++) {
          entries[j] = engine.evaluate(F.Together(F.Coefficient(row, c[j], F.C1)));
        }
        rows.add(entries);
      }
      basis = nullSpace(rows, c.length, engine);
    }
    List<IExpr> result = new ArrayList<>();
    for (IExpr[] vector : basis) {
      IASTAppendable solution = F.PlusAlloc(c.length);
      for (int i = 0; i < c.length; i++) {
        solution.append(F.Times(vector[i], F.Power(n, F.ZZ(i))));
      }
      result.add(engine.evaluate(F.Together(solution)));
    }
    return result;
  }

  /**
   * A basis of the null space of the coefficient matrix of the polynomial <code>equation</code> in
   * <code>var</code>, which is linear and homogeneous in the <code>unknowns</code>: the rows are the
   * powers of <code>var</code>, the columns the unknowns. The coefficients are read off the JAS
   * polynomial of <code>equation</code> and the elimination runs over the {@link EntryField} of the
   * other symbols and of a square root in <code>equation</code>.
   *
   * @return <code>null</code> if <code>equation</code> isn't such a polynomial with rational
   *         coefficients and at most one square root which is free of <code>var</code>
   */
  static List<IExpr[]> linearNullSpace(IExpr equation, ISymbol var, List<ISymbol> unknowns,
      EvalEngine engine) {
    try {
      IExpr radicand = singleRadicand(equation);
      if (radicand == NO_RADICAND || (radicand != null && !radicand.isFree(var, true))) {
        return null;
      }
      ISymbol t = F.Dummy("hypRoot");
      IExpr withRoot = radicand == null ? equation
          : engine.evaluate(F.Expand(replaceRadical(equation, radicand, t, engine)));
      IASTAppendable base = F.ListAlloc();
      for (IExpr v : new VariablesSet(withRoot).getVarList()) {
        if (!v.equals(var) && !v.equals(t) && !unknowns.contains(v)) {
          base.append(v);
        }
      }
      EntryField field = new EntryField(base, radicand, t, engine);
      IASTAppendable variables = F.ListAlloc(unknowns.size() + base.size() + 2);
      variables.append(var);
      unknowns.forEach(variables::append);
      for (IExpr v : field.symbols) {
        variables.append(v);
      }
      JASConvert<BigRational> jas = new JASConvert<>(variables, BigRational.ZERO);
      GenPolynomial<BigRational> poly = jas.expr2JAS(withRoot, false);
      if (poly == null) {
        return null;
      }
      int varIndex = variableIndex(jas, var);
      int[] unknownIndex = new int[unknowns.size()];
      for (int j = 0; j < unknownIndex.length; j++) {
        unknownIndex[j] = variableIndex(jas, unknowns.get(j));
      }
      GenPolynomialRing<BigRational> entryRing = field.ring;
      int[] symbolIndex = new int[field.symbols.argSize()];
      int[] symbolTarget = new int[field.symbols.argSize()];
      for (int r = 0; r < symbolIndex.length; r++) {
        IExpr symbol = field.symbols.get(r + 1);
        symbolIndex[r] = withRoot.isFree(symbol, true) ? -1 : variableIndex(jas, symbol);
        symbolTarget[r] = variableIndex(field.jas, symbol);
      }
      List<GenPolynomial<BigRational>[]> matrix = new ArrayList<>();
      for (Monomial<BigRational> monomial : poly) {
        ExpVector e = monomial.exponent();
        int row = (int) e.getVal(varIndex);
        int column = -1;
        for (int j = 0; j < unknownIndex.length; j++) {
          long exponent = e.getVal(unknownIndex[j]);
          if (exponent == 1 && column < 0) {
            column = j;
          } else if (exponent != 0) {
            return null;
          }
        }
        if (column < 0) {
          return null;
        }
        ExpVector entryExponent = ExpVector.create(entryRing.nvar);
        for (int r = 0; r < symbolIndex.length; r++) {
          if (symbolIndex[r] >= 0 && e.getVal(symbolIndex[r]) != 0) {
            entryExponent = entryExponent
                .sum(ExpVector.create(entryRing.nvar, symbolTarget[r], e.getVal(symbolIndex[r])));
          }
        }
        while (matrix.size() <= row) {
          @SuppressWarnings("unchecked")
          GenPolynomial<BigRational>[] zeros = new GenPolynomial[unknowns.size()];
          for (int j = 0; j < zeros.length; j++) {
            zeros[j] = entryRing.getZERO();
          }
          matrix.add(zeros);
        }
        GenPolynomial<BigRational>[] entries = matrix.get(row);
        entries[column] = entries[column].sum(monomial.coefficient(), entryExponent);
      }
      RingElem<?>[][] m = new RingElem<?>[matrix.size()][unknowns.size()];
      for (int r = 0; r < m.length; r++) {
        for (int j = 0; j < unknowns.size(); j++) {
          m[r][j] = field.fromPolynomial(matrix.get(r)[j]);
        }
      }
      return field.toExpressions(fieldNullSpace(m, unknowns.size(), field, engine));
    } catch (JASConversionException | ArithmeticException | ClassCastException
        | IllegalArgumentException e) {
      return null;
    }
  }

  /** The index of the JAS variable of <code>symbol</code> in an exponent vector. */
  private static int variableIndex(JASConvert<BigRational> jas, IExpr symbol)
      throws JASConversionException {
    GenPolynomial<BigRational> poly = jas.expr2JAS(symbol, false);
    int[] dependency =
        poly == null || poly.isZERO() ? new int[0] : poly.leadingExpVector().dependencyOnVariables();
    if (dependency.length != 1) {
      throw JASConversionException.FAILED;
    }
    return dependency[0];
  }

  /**
   * <code>expr</code> with <code>-Sqrt(d)</code> for <code>Sqrt(d)</code>: the powers
   * <code>d^(k/2)</code> with an odd <code>k</code> change their sign.
   */
  static IExpr conjugate(IExpr expr, IExpr d) {
    return expr.replaceAll(y -> {
      if (y.isPower() && y.base().equals(d) && y.exponent().isFraction()
          && ((IFraction) y.exponent()).denominator().equals(F.C2)) {
        return F.Negate(y);
      }
      return F.NIL;
    }).orElse(expr);
  }

  /**
   * The canonical form of the rational function <code>x</code> of its symbols and of one square
   * root <code>Sqrt(d)</code>: <code>alpha+beta*Sqrt(d)</code> with reduced rational functions
   * <code>alpha</code>, <code>beta</code>.
   *
   * @return {@link F#NIL} if <code>x</code> isn't such a function
   */
  @SuppressWarnings({"rawtypes"})
  static @AllowNIL IExpr canonicalForm(IExpr x, EvalEngine engine) {
    IExpr[] parts = radicalParts(x, engine);
    if (parts == null) {
      return F.NIL;
    }
    return parts[2] == null ? parts[0]
        : engine.evaluate(F.Plus(parts[0], F.Times(parts[1], F.Sqrt(parts[2]))));
  }

  /**
   * <code>{alpha, beta, d}</code> with <code>x == alpha+beta*Sqrt(d)</code> for the one square root
   * <code>Sqrt(d)</code> of the rational function <code>x</code>, and with reduced rational
   * functions <code>alpha</code>, <code>beta</code> of the other symbols; <code>beta</code> and
   * <code>d</code> are <code>null</code> if <code>x</code> has no square root.
   *
   * @return <code>null</code> if <code>x</code> isn't such a function
   */
  @SuppressWarnings({"rawtypes", "unchecked"})
  static IExpr[] radicalParts(IExpr x, EvalEngine engine) {
    try {
      IExpr radicand = singleRadicand(x);
      if (radicand == NO_RADICAND) {
        return null;
      }
      ISymbol t = F.Dummy("hypRoot");
      IExpr withRoot = radicand == null ? x : replaceRadical(x, radicand, t, engine);
      IASTAppendable base = F.ListAlloc();
      for (IExpr v : new VariablesSet(withRoot).getVarList()) {
        if (!v.equals(t)) {
          base.append(v);
        }
      }
      EntryField field = new EntryField(base, radicand, t, engine);
      RingElem element = field.fromExpr(x);
      if (radicand == null) {
        return new IExpr[] {field.toExpr(element), null, null};
      }
      IExpr alpha = F.C0;
      IExpr beta = F.C0;
      for (Monomial<Quotient<BigRational>> monomial : ((AlgebraicNumber<Quotient<BigRational>>) element).val) {
        IExpr coefficient = field.quotientExpr(monomial.coefficient());
        if (monomial.exponent().getVal(0) == 0) {
          alpha = coefficient;
        } else {
          beta = coefficient;
        }
      }
      return new IExpr[] {alpha, beta, radicand};
    } catch (JASConversionException | ArithmeticException | ClassCastException
        | IllegalArgumentException e) {
      return null;
    }
  }

  /** {@link #singleRadicand(IExpr)} for an expression with square roots of different radicands. */
  static final IExpr NO_RADICAND = F.Dummy("hypNoRadicand");

  /**
   * The radicand <code>d</code> of the square roots in <code>expr</code>, if all its powers with a
   * half-integer exponent have the same base.
   *
   * @return <code>null</code> if there is none, {@link #NO_RADICAND} if there are several
   */
  static IExpr singleRadicand(IExpr expr) {
    IExpr[] radicand = {null};
    boolean[] unique = {true};
    radicands(expr, radicand, unique);
    return unique[0] ? radicand[0] : NO_RADICAND;
  }

  private static void radicands(IExpr expr, IExpr[] radicand, boolean[] unique) {
    if (expr.isPower() && expr.exponent().isFraction()
        && ((IFraction) expr.exponent()).denominator().equals(F.C2)) {
      if (radicand[0] == null) {
        radicand[0] = expr.base();
      } else if (!radicand[0].equals(expr.base())) {
        unique[0] = false;
      }
      return;
    }
    if (expr.isAST()) {
      for (IExpr arg : (IAST) expr) {
        radicands(arg, radicand, unique);
      }
    }
  }

  /** <code>expr</code> with <code>d^(k/2)</code> written as <code>d^((k-1)/2)*t</code>. */
  static IExpr replaceRadical(IExpr expr, IExpr d, ISymbol t, EvalEngine engine) {
    return expr.replaceAll(y -> {
      if (y.isPower() && y.base().equals(d) && y.exponent().isFraction()) {
        IExpr k = engine.evaluate(F.Times(F.C2, y.exponent()));
        return F.Times(F.Power(d, F.Times(F.C1D2, F.Plus(k, F.CN1))), t);
      }
      return F.NIL;
    }).orElse(expr);
  }

  /**
   * The field of the rational functions in some symbols with rational coefficients, extended by
   * one square root <code>t = Sqrt(d)</code> if there is one: JAS quotients of polynomials, reduced
   * by a GCD and not by a factorization, and algebraic numbers modulo <code>t^2-d</code> over them.
   */
  @SuppressWarnings({"rawtypes", "unchecked"})
  private static final class EntryField {
    final EvalEngine engine;
    /** <code>d</code>, or <code>null</code> without a square root */
    final IExpr radicand;
    final ISymbol t;
    /** the symbols of the polynomials, <code>t</code> last if there is a square root */
    final IAST symbols;
    final JASConvert<BigRational> jas;
    final GenPolynomialRing<BigRational> ring;
    final int rootIndex;
    final JASConvert<BigRational> baseJas;
    final GenPolynomialRing<BigRational> baseRing;
    final int[] baseIndex;
    final int[] baseTarget;
    final QuotientRing<BigRational> quotients;
    final GenPolynomialRing<Quotient<BigRational>> rootRing;
    final AlgebraicNumberRing<Quotient<BigRational>> algebraic;

    EntryField(IAST baseSymbols, IExpr radicand, ISymbol t, EvalEngine engine)
        throws JASConversionException {
      this.engine = engine;
      this.radicand = radicand;
      this.t = t;
      IASTAppendable base = F.ListAlloc(baseSymbols.size() + 1);
      for (IExpr symbol : baseSymbols) {
        base.append(symbol);
      }
      if (base.isEmpty()) {
        base.append(F.Dummy("hypDummy"));
      }
      IASTAppendable all = base.copyAppendable();
      if (radicand != null) {
        all.append(t);
      }
      symbols = all;
      jas = new JASConvert<>(all, BigRational.ZERO);
      ring = jas.getPolynomialRingFactory();
      rootIndex = radicand == null ? -1 : variableIndex(jas, t);
      baseJas = new JASConvert<>(base, BigRational.ZERO);
      baseRing = baseJas.getPolynomialRingFactory();
      baseIndex = new int[base.argSize()];
      baseTarget = new int[base.argSize()];
      for (int r = 0; r < baseIndex.length; r++) {
        baseIndex[r] = variableIndex(jas, base.get(r + 1));
        baseTarget[r] = variableIndex(baseJas, base.get(r + 1));
      }
      quotients = new QuotientRing<>(baseRing);
      if (radicand == null) {
        rootRing = null;
        algebraic = null;
      } else {
        rootRing = new GenPolynomialRing<>(quotients, 1);
        Quotient<BigRational> d = baseQuotient(radicand);
        GenPolynomial<Quotient<BigRational>> modulus =
            rootRing.univariate(0, 2L).subtract(rootRing.getONE().multiply(d));
        algebraic = new AlgebraicNumberRing<>(modulus, true);
      }
    }

    /** The rational function <code>x</code> of the base symbols as a quotient. */
    private Quotient<BigRational> baseQuotient(IExpr x) throws JASConversionException {
      IExpr fraction = engine.evaluate(F.Together(x));
      GenPolynomial<BigRational> num =
          baseJas.expr2JAS(engine.evaluate(F.Numerator(fraction)), false);
      GenPolynomial<BigRational> den =
          baseJas.expr2JAS(engine.evaluate(F.Denominator(fraction)), false);
      if (num == null || den == null || den.isZERO()) {
        throw JASConversionException.FAILED;
      }
      return new Quotient<>(quotients, num, den);
    }

    RingElem zero() {
      return algebraic != null ? algebraic.getZERO() : quotients.getZERO();
    }

    RingElem one() {
      return algebraic != null ? algebraic.getONE() : quotients.getONE();
    }

    /** The integer <code>value</code> as an element of the field. */
    RingElem constant(long value) {
      return fromPolynomial(ring.getONE().multiply(new BigRational(value)));
    }

    /** The polynomial in {@link #symbols} as an element of the field. */
    RingElem fromPolynomial(GenPolynomial<BigRational> p) {
      Quotient<BigRational> sum = quotients.getZERO();
      GenPolynomial<Quotient<BigRational>> rootSum = rootRing == null ? null : rootRing.getZERO();
      for (Monomial<BigRational> monomial : p) {
        ExpVector e = monomial.exponent();
        ExpVector baseExponent = ExpVector.create(baseRing.nvar);
        for (int r = 0; r < baseIndex.length; r++) {
          long exponent = e.getVal(baseIndex[r]);
          if (exponent != 0) {
            baseExponent =
                baseExponent.sum(ExpVector.create(baseRing.nvar, baseTarget[r], exponent));
          }
        }
        Quotient<BigRational> coefficient = new Quotient<>(quotients,
            baseRing.getZERO().sum(monomial.coefficient(), baseExponent));
        if (rootSum != null) {
          rootSum = rootSum.sum(coefficient, ExpVector.create(1, 0, e.getVal(rootIndex)));
        } else {
          sum = sum.sum(coefficient);
        }
      }
      return rootSum != null ? new AlgebraicNumber<>(algebraic, rootSum) : sum;
    }

    /**
     * The rational function <code>x</code> of the symbols and of <code>Sqrt(d)</code> as an element
     * of the field.
     */
    RingElem fromExpr(IExpr x) throws JASConversionException {
      IExpr withRoot = radicand == null ? x : replaceRadical(x, radicand, t, engine);
      IExpr fraction = engine.evaluate(F.Together(withRoot));
      GenPolynomial<BigRational> num = jas.expr2JAS(engine.evaluate(F.Numerator(fraction)), false);
      GenPolynomial<BigRational> den =
          jas.expr2JAS(engine.evaluate(F.Denominator(fraction)), false);
      if (num == null || den == null || den.isZERO()) {
        throw JASConversionException.FAILED;
      }
      RingElem denominator = fromPolynomial(den);
      if (denominator.isZERO()) {
        throw JASConversionException.FAILED;
      }
      return (RingElem) fromPolynomial(num).divide(denominator);
    }

    /** The element as an expression, with <code>Sqrt(d)</code> for the square root. */
    IExpr toExpr(RingElem element) {
      if (element.isZERO()) {
        return F.C0;
      }
      if (algebraic == null) {
        return quotientExpr((Quotient<BigRational>) element);
      }
      GenPolynomial<Quotient<BigRational>> value = ((AlgebraicNumber<Quotient<BigRational>>) element).val;
      IASTAppendable sum = F.PlusAlloc(2);
      for (Monomial<Quotient<BigRational>> monomial : value) {
        long exponent = monomial.exponent().getVal(0);
        sum.append(F.Times(quotientExpr(monomial.coefficient()),
            F.Power(F.Sqrt(radicand), F.ZZ(exponent))));
      }
      return engine.evaluate(sum.oneIdentity0());
    }

    private IExpr quotientExpr(Quotient<BigRational> q) {
      return engine.evaluate(F.Divide(baseJas.rationalPoly2Expr(q.num, false),
          baseJas.rationalPoly2Expr(q.den, false)));
    }

    List<IExpr[]> toExpressions(List<RingElem[]> vectors) {
      List<IExpr[]> result = new ArrayList<>(vectors.size());
      for (RingElem[] vector : vectors) {
        IExpr[] expressions = new IExpr[vector.length];
        for (int j = 0; j < vector.length; j++) {
          expressions[j] = toExpr(vector[j]);
        }
        result.add(expressions);
      }
      return result;
    }
  }

  /**
   * Swaps the first row from <code>rank</code> on with a nonzero entry in column <code>col</code>
   * into row <code>rank</code>.
   *
   * @return <code>false</code> if there is no such row
   */
  private static <T> boolean movePivotRow(T[][] m, int rank, int col,
      java.util.function.Predicate<T> isZero) {
    for (int r = rank; r < m.length; r++) {
      if (!isZero.test(m[r][col])) {
        T[] swap = m[r];
        m[r] = m[rank];
        m[rank] = swap;
        return true;
      }
    }
    return false;
  }

  /**
   * A basis of the null space over the {@link EntryField} by Gauss-Jordan elimination. The basis
   * vectors are ordered by their free column, from the last column on. A matrix without rows has
   * the unit vectors as its basis.
   */
  @SuppressWarnings({"rawtypes", "unchecked"})
  private static List<RingElem[]> fieldNullSpace(RingElem[][] m, int columns, EntryField field,
      EvalEngine engine) {
    int[] pivotColumn = new int[m.length];
    boolean[] isPivot = new boolean[columns];
    int rank = 0;
    for (int col = 0; col < columns && rank < m.length; col++) {
      if (!movePivotRow(m, rank, col, RingElem::isZERO)) {
        continue;
      }
      RingElem inverse = (RingElem) m[rank][col].inverse();
      for (int j = col; j < columns; j++) {
        m[rank][j] = (RingElem) m[rank][j].multiply(inverse);
      }
      for (int r = 0; r < m.length; r++) {
        if (r != rank && !m[r][col].isZERO()) {
          engine.checkTimeLimit();
          RingElem factor = m[r][col];
          for (int j = col; j < columns; j++) {
            if (!m[rank][j].isZERO()) {
              m[r][j] = (RingElem) m[r][j].subtract((RingElem) factor.multiply(m[rank][j]));
            }
          }
        }
      }
      pivotColumn[rank] = col;
      isPivot[col] = true;
      rank++;
    }
    List<RingElem[]> result = new ArrayList<>();
    RingElem zero = field.zero();
    for (int free = columns - 1; free >= 0; free--) {
      if (isPivot[free]) {
        continue;
      }
      RingElem[] vector = new RingElem[columns];
      for (int j = 0; j < columns; j++) {
        vector[j] = zero;
      }
      vector[free] = field.one();
      for (int r = 0; r < rank; r++) {
        vector[pivotColumn[r]] = (RingElem) m[r][free].negate();
      }
      result.add(vector);
    }
    return result;
  }

  /**
   * The null space of <code>rows</code> over the {@link EntryField} of the symbols of its entries
   * and of one square root in them.
   *
   * @return <code>null</code> if an entry isn't such a rational function
   */
  private static List<IExpr[]> fieldNullSpace(List<IExpr[]> rows, int columns, EvalEngine engine) {
    try {
      IASTAppendable all = F.ListAlloc(rows.size() * columns);
      for (IExpr[] row : rows) {
        for (IExpr entry : row) {
          all.append(entry);
        }
      }
      IExpr radicand = singleRadicand(all);
      if (radicand == NO_RADICAND) {
        return null;
      }
      ISymbol t = F.Dummy("hypRoot");
      IExpr withRoot = radicand == null ? all : replaceRadical(all, radicand, t, engine);
      IASTAppendable base = F.ListAlloc();
      for (IExpr v : new VariablesSet(withRoot).getVarList()) {
        if (!v.equals(t)) {
          base.append(v);
        }
      }
      EntryField field = new EntryField(base, radicand, t, engine);
      RingElem<?>[][] m = new RingElem<?>[rows.size()][columns];
      for (int r = 0; r < m.length; r++) {
        for (int j = 0; j < columns; j++) {
          engine.checkTimeLimit();
          m[r][j] = field.fromExpr(rows.get(r)[j]);
        }
      }
      return field.toExpressions(fieldNullSpace(m, columns, field, engine));
    } catch (JASConversionException | ArithmeticException | ClassCastException
        | IllegalArgumentException e) {
      return null;
    }
  }

  /**
   * A basis of the null space of the matrix <code>rows</code> with <code>columns</code> columns. The
   * elimination runs over the field of the rational functions in the symbols of the entries and of a
   * square root in them if possible, else with <code>Together</code> for the entries. The basis
   * vectors are ordered by their free column, from the last column on.
   */
  static List<IExpr[]> nullSpace(List<IExpr[]> rows, int columns, EvalEngine engine) {
    List<IExpr[]> exact = fieldNullSpace(rows, columns, engine);
    if (exact != null) {
      return exact;
    }
    return togetherNullSpace(rows, columns, engine);
  }

  /**
   * A basis of the null space of the matrix <code>rows</code> by Gaussian elimination with
   * <code>Together</code> for the entries, ordered as by {@link #nullSpace(List, int, EvalEngine)}.
   */
  private static List<IExpr[]> togetherNullSpace(List<IExpr[]> rows, int columns,
      EvalEngine engine) {
    IExpr[][] m = new IExpr[rows.size()][];
    for (int r = 0; r < m.length; r++) {
      m[r] = rows.get(r).clone();
    }
    int[] pivotColumn = new int[m.length];
    boolean[] isPivot = new boolean[columns];
    int rank = 0;
    for (int col = 0; col < columns && rank < m.length; col++) {
      if (!movePivotRow(m, rank, col, IExpr::isZero)) {
        continue;
      }
      IExpr inverse = F.Power(m[rank][col], F.CN1);
      for (int j = col; j < columns; j++) {
        m[rank][j] = together(F.Times(m[rank][j], inverse), engine);
      }
      for (int r = 0; r < m.length; r++) {
        if (r != rank && !m[r][col].isZero()) {
          IExpr factor = m[r][col];
          for (int j = col; j < columns; j++) {
            if (!m[rank][j].isZero()) {
              m[r][j] = together(F.Subtract(m[r][j], F.Times(factor, m[rank][j])), engine);
            }
          }
        }
      }
      pivotColumn[rank] = col;
      isPivot[col] = true;
      rank++;
    }
    List<IExpr[]> result = new ArrayList<>();
    for (int free = columns - 1; free >= 0; free--) {
      if (isPivot[free]) {
        continue;
      }
      IExpr[] vector = new IExpr[columns];
      for (int j = 0; j < columns; j++) {
        vector[j] = F.C0;
      }
      vector[free] = F.C1;
      for (int r = 0; r < rank; r++) {
        vector[pivotColumn[r]] = together(F.Negate(m[r][free]), engine);
      }
      result.add(vector);
    }
    return result;
  }

  private static IExpr together(IExpr x, EvalEngine engine) {
    engine.checkTimeLimit();
    return engine.evaluate(F.Together(x));
  }

  /** <code>Product(n+shift+alpha)</code> over the <code>alphas</code>. */
  private IExpr linearProduct(List<IExpr> alphas, int shift) {
    IASTAppendable product = F.TimesAlloc(alphas.size());
    for (IExpr alpha : alphas) {
      product.append(F.Plus(n, F.ZZ(shift), alpha));
    }
    return product.oneIdentity1();
  }

  /** The monic factors of a product of linear factors, each as the list of its roots. */
  private static List<List<IExpr>> monicFactors(Map<IExpr, Integer> roots) {
    List<List<IExpr>> result = new ArrayList<>();
    result.add(new ArrayList<>());
    for (Map.Entry<IExpr, Integer> entry : roots.entrySet()) {
      List<List<IExpr>> extended = new ArrayList<>();
      for (List<IExpr> factor : result) {
        for (int multiplicity = 0; multiplicity <= entry.getValue(); multiplicity++) {
          List<IExpr> copy = new ArrayList<>(factor);
          for (int i = 0; i < multiplicity; i++) {
            copy.add(entry.getKey());
          }
          extended.add(copy);
          if (extended.size() > MAX_PAIRS) {
            return extended;
          }
        }
      }
      result = extended;
    }
    return result;
  }

  private Map<IExpr, Integer> linearRoots(IExpr poly) {
    return linearRoots(poly, n);
  }

  /**
   * The linear factors <code>var+alpha</code> of <code>poly</code>, as the <code>alpha</code>'s with
   * their multiplicities; factors of a higher degree are left out.
   *
   * @return <code>null</code> if <code>Factor</code> doesn't finish in time
   */
  private Map<IExpr, Integer> linearRoots(IExpr poly, ISymbol var) {
    Map<IExpr, Integer> result = new LinkedHashMap<>();
    List<Map.Entry<IExpr, Integer>> factors = factorPowers(poly, var);
    if (factors == null) {
      return null;
    }
    for (Map.Entry<IExpr, Integer> entry : factors) {
      IExpr[] linear = linearCoefficients(entry.getKey(), var);
      if (linear == null) {
        continue;
      }
      IExpr alpha = engine.evaluate(F.Together(F.Divide(linear[0], linear[1])));
      result.merge(alpha, entry.getValue(), Integer::sum);
    }
    return result;
  }
}
