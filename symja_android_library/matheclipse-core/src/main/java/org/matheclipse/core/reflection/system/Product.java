package org.matheclipse.core.reflection.system;

import static org.matheclipse.core.expression.F.Times;
import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.ListFunctions;
import org.matheclipse.core.builtin.RootsFunctions;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.TimeLimits;
import org.matheclipse.core.eval.exception.RecursionLimitExceeded;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.Iterator;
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
import org.matheclipse.core.interfaces.IIterator;
import org.matheclipse.core.interfaces.IRational;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.patternmatching.Matcher;
import org.matheclipse.core.reflection.system.rulesets.ProductRules;
import com.google.common.base.Suppliers;

public class Product extends ListFunctions.Table implements ProductRules {

  /**
   * The time limit of the limit of the partial products of an infinite product, and of the
   * simplification of its closed form.
   */
  private static final long LIMIT_SECONDS = 5L;

  /** The time limit of factoring a polynomial factor of an indefinite product. */
  private static final long FACTOR_MILLIS = 2000L;

  /** The number of indices for which an evaluated factor is compared with the original one. */
  private static final int CHECKED_INDICES = 5;

  private static com.google.common.base.Supplier<Matcher> MATCHER1;

  private static Matcher matcher1() {
    return MATCHER1.get();
  }

  public Product() {}

  /**
   * Product of expressions.
   *
   * <p>
   * See <a href="http://en.wikipedia.org/wiki/Multiplication#Capital_Pi_notation">Wikipedia
   * Multiplication</a>
   */
  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    return engine.hasUserOptions()
        ? Sum.evaluateWithStoredOptions(S.Product, ast,
            x -> evaluateProductCall((IAST) x, engine), engine)
        : evaluateProductCall(ast, engine);
  }

  private @AllowNIL IExpr evaluateProductCall(final IAST ast, EvalEngine engine) {
    {
      // Product[..., {Subscript[k, 1], 1, n}]: a subscript as the iterator variable, or a formal
      // symbol
      IExpr localized =
          org.matheclipse.core.eval.util.Iterator.evaluateWithLocalizedVariables(ast, engine);
      if (localized != null) {
        return localized;
      }
    }
    final IAST withOptions = Sum.withNormalOptions(ast, engine);
    if (withOptions != ast) {
      if (withOptions.isNIL()) {
        return F.NIL;
      }
      final IExpr result = engine.evaluate(withOptions);
      return result.isAST(S.Product) ? F.NIL : result;
    }
    if (ast.argSize() > 2 && ast.last().isRuleAST() && ast.last().first() != S.Assumptions) {
      return withOption(ast, engine);
    }
    if (Sum.hasAssumptionsOption(ast)) {
      // unevaluated under the assumptions, the product keeps its option
      return Sum.withAssumptionsOption(ast, engine);
    }
    IAST withValues = Sum.withIndexDependentValues(ast);
    if (withValues.isPresent()) {
      return withValues;
    }
    if (hasInvalidIterator(ast)) {
      // a count isn't an iterator, Product(x, 3) stays unevaluated
      return F.NIL;
    }
    final IExpr threaded = Sum.threadBounds(ast);
    if (threaded.isPresent()) {
      return threaded;
    }
    IExpr numericProduct = Sum.numericIteration(ast, Times(), engine);
    if (numericProduct.isPresent()) {
      return numericProduct;
    }
    if (Sum.isTermByTerm(ast, engine)) {
      // the factor isn't evaluated with symbolic iterator variables: OddQ(i) would be False for
      // each i of Product(If(OddQ(i),2,3), {i,1,4})
      IExpr factors = Sum.evaluateTerms(ast, Times(), engine);
      return factors.isPresent() ? factors : F.NIL;
    }
    if (!Sum.hasNumericIterators(ast)) {
      final IAST locals = NSum.iteratorVariables(ast);
      if (locals.exists(x -> x.isSymbol() && ((ISymbol) x).hasAssignedSymbolValue())) {
        // the bounds see an outer value of an index, the factors don't: with j=2 the factor j^2 of
        // Product(j^2, {j,1,n}) isn't 4
        final IAST withEvaluatedBounds = Sum.evaluateIteratorBounds(ast, engine);
        return withEvaluatedBounds.isPresent() ? withEvaluatedBounds
            : engine.evalBlock(() -> symbolicProduct(ast, engine), locals);
      }
    }
    return symbolicProduct(ast, engine);
  }

  /**
   * The product for an option other than <code>Assumptions</code> which hasn't its default value:
   * <code>Method</code> selects nothing, <code>VerifyConvergence -> False</code> doesn't print the
   * message for a divergent product, and <code>GenerateConditions -> True</code> adds the condition
   * for a symbolic upper limit.
   *
   * @return {@link F#NIL} if the product stays unevaluated
   */
  private static @AllowNIL IExpr withOption(IAST ast, EvalEngine engine) {
    final IExpr option = ast.last();
    final IAST product = ast.removeAtCopy(ast.argSize());
    if (option.first() == S.Regularization) {
      return F.NIL;
    }
    final IExpr result = option.first() == S.VerifyConvergence ? engine.evalQuiet(product)
        : engine.evaluate(product);
    if (!result.isFreeAST(S.Product)) {
      return F.NIL;
    }
    return option.first() == S.GenerateConditions && product.isAST2() && result.isSpecialsFree()
        ? Sum.withRangeCondition(result, product, engine)
        : result;
  }

  /**
   * The product, whose iterator variables have no outer values.
   *
   * @return {@link F#NIL} if the product has no closed form
   */
  private @AllowNIL IExpr symbolicProduct(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isList()) {
      if (ast.exists(x -> Sum.isEmptyRange(x), 2)) {
        // no factor, which could tell the length of the list
        return F.C1;
      }
      // Product({f,g},{i,1,n}) is the list of the two products
      return arg1.mapThread(ast, 1);
    }
    if (arg1.isAST()) {
      // F.expand() falls back to its argument and never returns NIL
      arg1 = F.expand(arg1, false, false, false);
    }
    if (ast.isAST2() && ast.arg2().isList() && ast.arg2().argSize() == 3
        && ast.arg2().first().isSymbol()
        && engine.evaluate(ast.arg2().second()).isNegativeInfinity()) {
      final IExpr value = productFromNegativeInfinity(arg1, (ISymbol) ast.arg2().first(),
          engine.evaluate(ast.arg2().last()), engine);
      if (value.isPresent()) {
        return value;
      }
      final IAST evaluated = preevaluateFactor(ast, engine);
      return evaluated.equals(ast) ? F.NIL : evaluated;
    }
    if (ast.isAST2() && ast.arg2().isList() && ast.arg2().argSize() == 3
        && ast.arg2().first().isSymbol()) {
      // a zero or pole of a factor on the range: not the products of the factors, each of which
      // is 0 or a pole for every n
      ISymbol k = (ISymbol) ast.arg2().first();
      IExpr from = engine.evaluate(ast.arg2().second());
      IExpr to = engine.evaluate(ast.arg2().last());
      IExpr pochhammer = pochhammerProduct(arg1, k, from, to, engine);
      if (pochhammer.isPresent()) {
        // if the form doesn't agree with the multiplied out products, the products of the factors
        // below are 0 or a pole for every n too
        return agreesWithPartialProducts(pochhammer, arg1, k, from, to, engine) ? pochhammer
            : F.NIL;
      }
      IExpr telescoping = telescopingProduct(arg1, k, from, to, engine);
      if (telescoping.isPresent()
          && agreesWithPartialProducts(telescoping, arg1, k, from, to, engine)) {
        return telescoping;
      }
      IExpr shifted = shiftTelescopingProduct(arg1, k, from, to, engine);
      if (shifted.isPresent() && agreesWithPartialProducts(shifted, arg1, k, from, to, engine)) {
        return shifted;
      }
    }
    // the products of the factors of an infinite product may diverge, while their product doesn't;
    // over numeric bounds the factors are multiplied out, splitting and simplifying their products
    // only costs time: Product((1+x^k)^10/(1-x^(4*k-2))^4, {k,1,20})
    final boolean infiniteRange = ast.last().isList() && ast.last().argSize() >= 3
        && (ast.last().last().isInfinity() || ast.last().second().isNegativeInfinity());
    if (arg1.isTimes() && !infiniteRange && !Sum.hasNumericIterators(ast)
        && !isLinearIn(arg1, ast.last(), engine)) {
      IExpr resultTimes = engine.evaluate(arg1.mapThread(ast, 1));
      if (resultTimes.isTimes()) {
        return factorialsToGamma(engine.evaluate(F.FullSimplify(resultTimes)), engine);
      }
      return resultTimes;
    }
    IAST preevaledProduct = preevaluateFactor(ast, engine);
    if (preevaledProduct != ast && !preevaledProduct.equals(ast)) {
      // continue with the evaluated arguments, so that a product which can't be computed is
      // returned with them
      return preevaledProduct;
    }
    arg1 = preevaledProduct.arg1();
    final IExpr result = evaluateProduct(preevaledProduct, arg1, false, engine);
    if (result.isNIL() && (isVanishing(preevaledProduct, engine)
        || (infiniteRange && hasZeroFactor(preevaledProduct, engine)))) {
      return F.C0;
    }
    return result;
  }

  /**
   * <code>Product(f(k), {k, -Infinity, to})</code> as the product of <code>f(-k)</code> from
   * <code>-to</code> to <code>Infinity</code>, and for <code>to == Infinity</code> as the product
   * of <code>f(k)*f(-k)</code>'s two halves <code>k &gt;= 0</code> and <code>k &lt; 0</code>, each
   * of which has to converge.
   *
   * @return {@link F#NIL} if one of these products has no closed form
   */
  private static @AllowNIL IExpr productFromNegativeInfinity(IExpr f, ISymbol k, IExpr to,
      EvalEngine engine) {
    if (to.isNegativeInfinity()) {
      return F.NIL;
    }
    final IExpr reflected = engine.evaluate(F.subst(f, k, F.Negate(k)));
    if (!to.isInfinity()) {
      return closedProduct(F.Product(reflected, F.list(k, F.Negate(to), F.CInfinity)), engine);
    }
    final IAST upper = F.Product(f, F.list(k, F.C0, F.CInfinity));
    final IAST lower = F.Product(reflected, F.list(k, F.C1, F.CInfinity));
    if (hasZeroFactor(upper, engine) || hasZeroFactor(lower, engine)) {
      return F.C0;
    }
    final IExpr first = closedProduct(upper, engine);
    if (first.isNIL()) {
      return F.NIL;
    }
    final IExpr second = closedProduct(lower, engine);
    return second.isNIL() ? F.NIL : engine.evaluate(F.Simplify(F.Times(first, second)));
  }

  /** The value of <code>product</code>, {@link F#NIL} if it has no closed form. */
  private static @AllowNIL IExpr closedProduct(IAST product, EvalEngine engine) {
    final IExpr value = engine.evaluate(product);
    return value.isFreeAST(S.Product) && value.isSpecialsFree() ? value : F.NIL;
  }

  /** The number of indices at which a factor of an infinite product is tested for 0. */
  private static final int ZERO_TEST_INDICES = 32;

  /**
   * Whether one of the first factors of <code>Product(f, {k, a, Infinity})</code> is exactly
   * <code>0</code> and none has a pole: each partial product from this index on is <code>0</code>.
   */
  private static boolean hasZeroFactor(IAST ast, EvalEngine engine) {
    if (!Sum.hasInfiniteRange(ast) || !ast.arg2().second().isInteger()) {
      return false;
    }
    final IExpr k = ast.arg2().first();
    final IExpr factor = ast.arg1();
    final IInteger from = (IInteger) ast.arg2().second();
    return TimeLimits.callOrNil(engine, () -> {
      boolean isZero = false;
      for (int i = 0; i < ZERO_TEST_INDICES; i++) {
        final IExpr value = engine.evalQuiet(F.subst(factor, k, from.add(F.ZZ(i))));
        if (!value.isIndeterminateFree() || value.isDirectedInfinity()) {
          return S.False;
        }
        isZero |= value.isZero();
      }
      return isZero && isFiniteFrom(factor, k, from, engine) ? S.True : S.False;
    }, org.matheclipse.core.basic.MachineProfile.millis(PARTIAL_PRODUCT_MILLIS)).isTrue();
  }

  /**
   * Whether <code>f</code> is known to be finite for every integer <code>k &gt;= from</code>, decided
   * from its parts.
   */
  private static boolean isFiniteFrom(IExpr f, IExpr k, IInteger from, EvalEngine engine) {
    if (f.isFree(k, true)) {
      return f.isSpecialsFree();
    }
    if (f.equals(k)) {
      return true;
    }
    if (f.isPlus() || f.isTimes()) {
      return ((IAST) f).forAll(x -> isFiniteFrom(x, k, from, engine));
    }
    if (f.isPower()) {
      final IExpr base = f.base();
      final IExpr exponent = f.exponent();
      if (exponent.isFree(k, true) && exponent.isNegative()
          && base.isFunctionID(ID.Gamma, ID.Factorial) && base.isAST1()) {
        // 1/Gamma(x) has no poles
        return isFiniteFrom(base.first(), k, from, engine);
      }
      return isFiniteFrom(base, k, from, engine) && isFiniteFrom(exponent, k, from, engine)
          && (isNonNegativeFrom(exponent, k, from, engine)
              || isNonZeroFrom(base, k, from, engine));
    }
    if (!f.isAST()) {
      return false;
    }
    if (!f.head().isBuiltInSymbol()) {
      // a function without a definition has general values
      return f.head().isSymbol();
    }
    switch (((IBuiltInSymbol) f.head()).ordinal()) {
      case ID.Sin:
      case ID.Cos:
      case ID.Sinh:
      case ID.Cosh:
      case ID.Erf:
      case ID.Erfc:
      case ID.Abs:
      case ID.Floor:
      case ID.Ceiling:
      case ID.Round:
        return f.isAST1() && isFiniteFrom(f.first(), k, from, engine);
      case ID.Log:
        return f.isAST1() && isFiniteFrom(f.first(), k, from, engine)
            && isNonZeroFrom(f.first(), k, from, engine);
      case ID.Gamma:
        return f.isAST1() && isGreaterFrom(f.first(), F.C0, k, from, engine);
      case ID.Factorial:
      case ID.HarmonicNumber:
        return f.isAST1() && isGreaterFrom(f.first(), F.CN1, k, from, engine);
      case ID.Zeta:
        return f.isAST1() && isGreaterFrom(f.first(), F.C1, k, from, engine);
      case ID.Prime:
        return f.first().equals(k) && from.isPositive();
      case ID.BesselJZero:
        return f.isAST2() && f.second().equals(k) && f.first().isFree(k, true)
            && from.isPositive();
      default:
        return false;
    }
  }

  /**
   * Whether <code>f</code> is free of <code>k</code> and not negative, or a polynomial of degree
   * <code>1</code> which is positive for the integers from <code>from</code>.
   */
  private static boolean isNonNegativeFrom(IExpr f, IExpr k, IInteger from, EvalEngine engine) {
    if (f.isFree(k, true)) {
      return f.isNonNegativeResult();
    }
    if (!f.isPolynomial(F.list(k))) {
      return false;
    }
    final IExpr coefficients = engine.evalQuiet(F.CoefficientList(f, k));
    // 0^0 has no value
    return coefficients.isList2() && coefficients.second().isPositiveResult()
        && engine.evalQuiet(F.subst(f, k, from)).isPositiveResult();
  }

  /** Whether the finite <code>f</code> is known not to be 0 for the integers from <code>from</code>. */
  private static boolean isNonZeroFrom(IExpr f, IExpr k, IInteger from, EvalEngine engine) {
    if (f.isFree(k, true)) {
      return !f.isZero();
    }
    if (f.isTimes()) {
      return ((IAST) f).forAll(x -> isNonZeroFrom(x, k, from, engine));
    }
    if (f.isPower()) {
      return isNonZeroFrom(f.base(), k, from, engine);
    }
    if (f.isFunctionID(ID.Gamma, ID.Factorial, ID.Cosh, ID.Prime, ID.BesselJZero)) {
      return true;
    }
    if (!f.isFree(x -> x.isInexactNumber(), false)) {
      return isGreaterFrom(f, F.C0, k, from, engine);
    }
    final IExpr numerator = engine.evalQuiet(F.Numerator(F.Together(f)));
    if (numerator.isPolynomial(F.list(k))) {
      return Sum.integerZeros(numerator, k, engine).stream().allMatch(zero -> zero.isLT(from));
    }
    return isGreaterFrom(f, F.C0, k, from, engine);
  }

  /** Whether <code>f &gt; bound</code> is known for every integer <code>k &gt;= from</code>. */
  private static boolean isGreaterFrom(IExpr f, IExpr bound, IExpr k, IInteger from,
      EvalEngine engine) {
    return engine.evalQuiet(F.Refine(F.Greater(f, bound),
        F.And(F.Element(k, S.Integers), F.GreaterEqual(k, from)))).isTrue();
  }

  /** Whether <code>factor</code> has a limit of absolute value less than <code>1</code>. */
  private static boolean isLimitBelowOne(IExpr factor, IExpr k, EvalEngine engine) {
    final IExpr limit = factor.isFree(k, true) ? factor
        : engine.evalQuiet(F.Limit(factor, F.Rule(k, F.CInfinity)));
    return limit.isNumericFunction(true) && engine.evalTrue(F.Less(F.Abs(limit), F.C1));
  }

  /**
   * Whether the factors of an infinite product <code>Product(f, {k, a, Infinity})</code> have a
   * limit of absolute value less than <code>1</code>: then the partial products tend to
   * <code>0</code>. The value is the one for general values of the parameters of <code>f</code>.
   */
  private static boolean isVanishing(IAST ast, EvalEngine engine) {
    if (!Sum.hasInfiniteRange(ast) || !ast.arg2().second().isInteger()) {
      return false;
    }
    final IExpr k = ast.arg2().first();
    final IExpr factor = ast.arg1();
    if (!isLimitBelowOne(factor, k, engine)) {
      return false;
    }
    // a factor with a pole on the range has no product
    final IInteger from = (IInteger) ast.arg2().second();
    final IExpr denominator = engine.evalQuiet(F.Denominator(F.Together(factor)));
    for (IInteger zero : Sum.integerZeros(denominator, k, engine)) {
      if (!zero.isLT(from)) {
        return false;
      }
    }
    // the poles of a factor which is no rational function, like 1/(2^k-8), are near the start
    final int indices = denominator.isPolynomial(F.list(k)) ? 1 : POLE_TEST_INDICES;
    for (int i = 0; i < indices; i++) {
      engine.checkTimeLimit();
      final IExpr value = engine.evalQuiet(F.subst(factor, k, from.add(F.ZZ(i))));
      if (!value.isIndeterminateFree() || value.isDirectedInfinity()) {
        return false;
      }
    }
    return true;
  }

  /** The number of indices at which a factor which is no rational function is tested for a pole. */
  private static final int POLE_TEST_INDICES = 32;

  /**
   * Evaluate the arguments of the product with dummies for the symbols of the factor. If the values
   * of the symbols make the factor of a symbolic product a list, as <code>v+{0,k}</code> with
   * <code>v={3,5}</code>, it is evaluated with these values.
   */
  private static IAST preevaluateFactor(IAST ast, EvalEngine engine) {
    final IExpr factor = ast.arg1();
    if (factor.isAST() && !Sum.hasNumericIterators(ast)
        && !factor.isFree(x -> x.isSymbol() && !x.isBuiltInSymbol()
            && (((ISymbol) x).hasAssignedSymbolValue() || ((ISymbol) x).getRulesData() != null),
            true)) {
      IAST withValues = engine.preevalForwardBackwardAST(ast, 1, true);
      IExpr evaluated = withValues.arg1();
      if (!evaluated.isFree(S.List, true) && !evaluated.equals(factor)
          && agreesAtFirstIndices(ast, evaluated, engine)) {
        return withValues;
      }
    }
    return Sum.hasNumericIterators(ast) && Sum.hasIndexInParameter(ast, engine) ? ast
        : engine.preevalForwardBackwardAST(ast, 1);
  }

  /**
   * Whether the factor evaluated with symbolic iterator variables has the values of the original
   * factor at the first indices. It doesn't if a test like <code>PrimeQ(k)</code> was decided for
   * the symbol <code>k</code>.
   *
   * @param ast the product with the original factor
   * @param evaluated the factor evaluated with symbolic iterator variables
   */
  private static boolean agreesAtFirstIndices(IAST ast, IExpr evaluated, EvalEngine engine) {
    final int[] from = new int[ast.size()];
    for (int i = 2; i < ast.size(); i++) {
      IExpr spec = ast.get(i);
      int start = spec.isList() && spec.argSize() >= 3 ? spec.second().toIntDefault() : 1;
      from[i] = F.isPresent(start) ? start : 1;
    }
    return TimeLimits.callOrNil(engine, () -> {
      for (int i = 0; i < CHECKED_INDICES; i++) {
        IASTAppendable rules = F.ListAlloc(ast.argSize());
        for (int j = 2; j < ast.size(); j++) {
          IExpr spec = ast.get(j);
          if (spec.isList() && spec.first().isVariable()) {
            // different values for different variables
            rules.append(F.Rule(spec.first(), F.ZZ(from[j] + (i * (j - 1)) % CHECKED_INDICES)));
          }
        }
        IExpr expected = engine.evalQuiet(ast.arg1().replaceAll(rules).orElse(ast.arg1()));
        IExpr actual = engine.evalQuiet(evaluated.replaceAll(rules).orElse(evaluated));
        if (!expected.equals(actual) && !engine.evalQuiet(F.Equal(expected, actual)).isTrue()) {
          return S.False;
        }
      }
      return S.True;
    }, org.matheclipse.core.basic.MachineProfile.millis(PARTIAL_PRODUCT_MILLIS)).isTrue();
  }

  protected static IExpr evaluateProduct(final IAST preevaledProduct, IExpr arg1,
      boolean approximationMode, EvalEngine engine) {
    if (Sum.hasSymbolicCount(preevaledProduct)) {
      return F.NIL;
    }
    if (preevaledProduct.argSize() >= 2) {
      final IExpr lastArg = preevaledProduct.last();
      final IAST list = lastArg.makeList();

      if (list.isAST1()) {
        // indefinite product case
        IExpr variable = list.arg1();
        if (variable.isVariable()) {
          IExpr arg = preevaledProduct.arg1();
          if (preevaledProduct.arg1().isFree(variable)) {
            return indefiniteProduct(preevaledProduct, variable);
          }
          if (arg.isPower() && arg.equalsAt(1, variable) && arg.exponent().isFree(variable)) {
            return productPowerFormula(arg, variable, F.C1, variable.dec());
          }
          if (arg.equals(variable)) {
            // the indefinite product of n: n!/(n-1)! == n
            return F.Factorial(F.Plus(F.CN1, variable));
          }
          if (preevaledProduct.isAST2()) {
            IExpr factors = indefiniteProductOfFactors(arg, variable, true, engine);
            if (factors.isPresent()) {
              return factors;
            }
            factors = indefiniteAsDefiniteProduct(arg, variable, engine);
            if (factors.isPresent()) {
              return factors;
            }
          }
        }
      }

      // the variables of the outer iterators are symbolic while the innermost product is reduced
      // on its own; a global value like i=7 in Product(x,{i,2},{x,1,i}) must not leak into it
      final IAST outerVariables = Iterator.outerIteratorVariables(preevaledProduct);
      if (preevaledProduct.argSize() >= 2) {
        IAST productForm = preevaledProduct;
        IAST lastList = list;
        if (list.isAST2() && !list.arg2().isList()) {
          // Product(f(x),..., {x, a}) ==> Product(f(x),..., {x, 1, a})
          lastList = F.List(list.arg1(), F.C1, list.arg2());
          productForm = productForm.setAtCopy(productForm.argSize(), lastList);
        }

        if (productForm.argSize() > 2) {
          // Multiple iterators: Evaluate the innermost product recursively. Quietly, like Sum: its
          // bounds may use an outer variable, e.g. list[[i]], which is symbolic here.
          IAST reducedProductForm = F.Product(productForm.arg1(), lastList);
          IExpr reducedResult =
              engine.evalBlock(() -> engine.evalQuietNIL(reducedProductForm), outerVariables);
          if (reducedResult.isPresent() && !reducedResult.equals(reducedProductForm)
              && !Iterator.losesVariable(lastList, reducedResult, outerVariables)) {
            IASTAppendable result = productForm.removeAtClone(productForm.argSize());
            result.set(1, reducedResult);
            return result;
          }
        } else {
          // Single iterator: apply pattern matcher rules if any
          IExpr result = matcher1().apply(productForm);
          if (result.isPresent()) {
            return result;
          }
        }
      }

      IExpr argN = lastArg;
      IIterator<IExpr> iterator = null;

      // === 1. SYMBOLIC REDUCTION INTERCEPT ===
      // Executed before evaluateTableThrow to prevent dummy variable shadowing
      // when limits contain the iterator variable symbolically.
      if (preevaledProduct.argSize() >= 2 && argN.isList()) {
        // A zero factor does NOT make the product zero on its own: an empty range is the empty
        // product 1, so Product(0,{i,1,0}) is 1 and not 0. The range is examined below.
        try {
          iterator =
              Iterator.createLocal((IAST) argN, preevaledProduct.argSize(), outerVariables, engine);
        } catch (final ValidateException ve) {
          return Errors.printMessage(S.Product, ve, engine);
        }

        // A list style iterator like {e, {2,1,1,1}} has no lower/upper limit and no step
        // ({@link IIterator} returns null for those). The symbolic reduction below only applies to
        // iterators with real limits; leave the list case to the numerical unrolling fallback.
        if (iterator != null && iterator.isValidVariable() && iterator.getLowerLimit() != null
            && iterator.getUpperLimit() != null && iterator.getStep() != null) {
          if (iterator.getUpperLimit().isInfinity()) {
            if (arg1.isOne()) {
              return F.C1;
            }
            if (arg1.isZero()) {
              // an infinite range is never the empty product
              return F.C0;
            }
            if (arg1.isPositiveResult() && arg1.isIntegerResult()) {
              return F.CInfinity;
            }
          }

          if (!iterator.isNumericFunction() && iterator.getStep().isOne()) {
            final ISymbol var = iterator.getVariable();
            final IExpr from = iterator.getLowerLimit();
            final IExpr to = iterator.getUpperLimit();

            if (to.isInfinity() && preevaledProduct.isAST2()) {
              if (from.isInteger()) {
                // an Euler product of a rational function of Prime(k)
                IExpr zetaForm = org.matheclipse.core.numerics.series.EulerProduct
                    .zetaProduct(arg1, var, from.toLongDefault(), engine);
                if (zetaForm.isNIL()) {
                  zetaForm = primePowerProduct(arg1, var, (IInteger) from, engine);
                }
                if (zetaForm.isPresent()) {
                  return zetaForm;
                }
                IExpr divergent = org.matheclipse.core.numerics.series.EulerProduct
                    .divergentProduct(arg1, var, from.toLongDefault(), engine);
                if (divergent.isPresent()) {
                  return divergent.isZero() ? F.C0
                      : Errors.printMessage(S.Product, "div", F.List(), engine);
                }
                IExpr besselForm = besselZeroProduct(arg1, var, (IInteger) from, engine);
                if (besselForm.isPresent()) {
                  return besselForm;
                }
                IExpr pairs = alternatingRationalProduct(arg1, var, (IInteger) from, engine);
                if (pairs.isPresent()) {
                  return pairs;
                }
              }
              IExpr qForm = qPochhammerProduct(arg1, var, from, F.NIL, engine);
              if (qForm.isNIL()) {
                qForm = geometricQuotientProduct(arg1, var, from, engine);
              }
              if (qForm.isPresent()) {
                return qForm;
              }
              IExpr gammaForm = infiniteRationalProduct(arg1, var, from, engine);
              if (gammaForm.isPresent()) {
                if (gammaForm.isDirectedInfinity()) {
                  // the partial products grow beyond every bound
                  return Errors.printMessage(S.Product, "div", F.List(), engine);
                }
                return gammaForm;
              }
              IExpr doubling = infiniteDoublingProduct(arg1, var, from, engine);
              if (doubling.isNIL()) {
                doubling = infiniteHalvingProduct(arg1, var, from, engine);
              }
              if (doubling.isPresent()) {
                return doubling;
              }
              if (isRationalWithParameters(arg1, var, engine)) {
                // the root sums differ by a symbolic amount: whether the partial products tend
                // to 0 or diverge depends on its sign, which Limit doesn't know either
                return F.NIL;
              }
              if (from.isInteger()) {
                final IExpr divergent = divergentPowerProduct(arg1, var, (IInteger) from, engine);
                if (divergent.isPresent()) {
                  return divergent.isZero() ? F.C0
                      : Errors.printMessage(S.Product, "div", F.List(), engine);
                }
              }
              // the limit of the partial products: a closed form with Infinity substituted is
              // Gamma(Infinity)^2/Gamma(Infinity)^2, Indeterminate
              ISymbol upper = F.Dummy("m");
              IExpr partial = tryClosedFormReduction(arg1, var, from, upper, engine);
              if (partial.isPresent()) {
                IExpr limit = engine.evalQuiet(F.TimeConstrained(
                    F.Limit(partial, F.Rule(upper, F.CInfinity)), F.ZZ(LIMIT_SECONDS)));
                if (limit.isFree(x -> x.isAST(S.Limit) || x == S.Indeterminate || x == S.$Aborted,
                    true) && limit.isFree(upper)) {
                  if (limit.isDirectedInfinity()) {
                    return Errors.printMessage(S.Product, "div", F.List(), engine);
                  }
                  return engine.evaluate(F.Simplify(limit));
                }
              }
            }
            if (to.isInfinity() && preevaledProduct.isAST2()) {
              IExpr logSum = exponentialOfLogSum(arg1, var, from, engine);
              if (logSum.isPresent()) {
                return logSum;
              }
            }
            // Divert to the Hypergeometric Symbolic Product Engine
            IExpr symProd = to.isInfinity() && hasVariablePower(arg1, var) ? F.NIL
                : tryClosedFormReduction(arg1, var, from, to, engine);
            if (symProd.isPresent() && to.isInfinity()
                && (!engine.evalQuiet(symProd).isFree(S.Indeterminate, true)
                    || hasInfiniteSpecialArgument(symProd))) {
              // no value of the partial products' limit: not Indeterminate, and not
              // Pochhammer(1+a, Infinity)
              symProd = F.NIL;
            }
            if (symProd.isPresent() && !to.isInfinity() && preevaledProduct.isAST2()
                && !agreesWithPartialProducts(symProd, arg1, var, from, to, engine)) {
              symProd = F.NIL;
            }
            if (symProd.isNIL() && !to.isInfinity()) {
              // Product(1 - a*q^k, {k, 0, n}) == QPochhammer(a, q, n+1)
              IExpr qForm = qPochhammerProduct(arg1, var, from, to, engine);
              if (qForm.isPresent() && (!preevaledProduct.isAST2()
                  || agreesWithPartialProducts(qForm, arg1, var, from, to, engine))) {
                symProd = qForm;
              }
            }
            if (symProd.isPresent()) {

              // Simplify the result to ensure factorial ratios are reduced
              symProd = engine.evaluate(F.Simplify(symProd));
              symProd = factorialsToGamma(symProd, engine);

              if (preevaledProduct.isAST2()) {
                return symProd;
              }
              IASTAppendable result = preevaledProduct.removeAtClone(preevaledProduct.argSize());
              result.set(1, symProd);
              return result;
            }

            // Universal evaluation for terms free of the iterator
            if (arg1.isFree(var)) {
              IExpr count = engine.evaluate(F.Simplify(F.Plus(F.Subtract(to, from), F.C1)));
              // an empty range is the empty product, whatever the factor is; in particular
              // Power(0, 0) must not be reached here
              IExpr evalPower = count.isNonPositiveResult() ? F.C1 : F.Power(arg1, count);
              if (preevaledProduct.isAST2()) {
                return engine.evaluate(evalPower);
              }
              IASTAppendable result = preevaledProduct.removeAtClone(preevaledProduct.argSize());
              result.set(1, engine.evaluate(evalPower));
              return result;
            }
          } else if (!iterator.isNumericFunction() && !iterator.getStep().isOne()) {
            // A stepped iterator is reindexed onto a step of 1 and multiplied again; the symbolic
            // reduction above assumes a step of 1.
            IExpr steppedProduct = steppedProduct(arg1, iterator, engine);
            if (steppedProduct.isPresent()) {
              if (preevaledProduct.isAST2()) {
                return steppedProduct;
              }
              IASTAppendable result = preevaledProduct.removeAtClone(preevaledProduct.argSize());
              result.set(1, steppedProduct);
              return result;
            }
          }
        }
      }

      // === 2. NUMERICAL UNROLLING FALLBACK ===
      try {
        IExpr temp = Sum.evaluateTerms(preevaledProduct, Times(), engine);
        if (temp.isPresent()) {
          return temp;
        }
      } catch (final ValidateException ve) {
        return Errors.printMessage(S.Product, ve, engine);
      } catch (RecursionLimitExceeded rle) {
        return recursionLimitMessage(S.Product, preevaledProduct, engine);
      }

      // === 3. FINAL MANUAL LOOP EVALUATION ===
      if (iterator != null) {
        try {
          if (preevaledProduct.argSize() > 2) {
            return F.NIL;
          }
          IAST resultList = Times();
          IExpr temp = evaluateLast(preevaledProduct.arg1(), iterator, resultList, F.C1, S.Product);
          if (temp.isNIL() || temp.equals(resultList)) {
            return F.NIL;
          }
          return temp;
        } catch (final ValidateException ve) {
          return Errors.printMessage(S.Product, ve, engine);
        } catch (RecursionLimitExceeded rle) {
          return recursionLimitMessage(S.Product, preevaledProduct, engine);
        }
      }
    }
    return F.NIL;
  }

  /**
   * <code>Product(f, {k, a, n})</code> of a rational function <code>f</code> with linear factors,
   * one of which has an integer zero or pole <code>r &gt;= a</code> on the range of a symbolic
   * <code>n</code>: <code>Product(k-r, {k, a, n}) == Pochhammer(a-r, n-a+1)</code>, which is 0 (or
   * the pole) only from <code>n == r</code> on. The Gamma form <code>Gamma(n+1-r)/Gamma(a-r)</code>
   * has a pole in its denominator and gave 0 or ComplexInfinity for every <code>n</code>:
   * <code>Product((k-3)/(k+1), {k, 1, n})</code> is -1 for <code>n == 1</code>.
   *
   * @return {@link F#NIL} if <code>f</code> isn't of this kind
   */
  private static @AllowNIL IExpr pochhammerProduct(IExpr f, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || to.isInteger() || to.isInfinity() || !to.isFree(k, true)
        || f.isFree(k, true)) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(f));
    IExpr count = engine.evaluate(F.Plus(F.Subtract(to, from), F.C1));
    IASTAppendable result = F.TimesAlloc(8);
    boolean[] integerRootOnRange = {false};
    if (!pochhammerFactors(engine.evaluate(F.Numerator(together)), k, (IInteger) from, count,
        F.C1, result, integerRootOnRange, engine)
        || !pochhammerFactors(engine.evaluate(F.Denominator(together)), k, (IInteger) from,
            count, F.CN1, result, integerRootOnRange, engine)
        || !integerRootOnRange[0]) {
      return F.NIL;
    }
    return engine.evaluate(result);
  }

  /**
   * <code>Product(f, {k, a, n})</code> for a symbolic <code>n</code> if the factors cancel in
   * pairs: <code>f(k) == g(k)/g(k+1)</code> gives <code>g(a)/g(n+1)</code>. Also
   * <code>Product(k^(c*k), {k, 1, n}) == Hyperfactorial(n)^c</code>.
   *
   * @return {@link F#NIL} if <code>f</code> isn't of this kind
   */
  private static @AllowNIL IExpr telescopingProduct(IExpr f, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (!from.isInteger() || to.isNumber() || to.isInfinity() || !to.isFree(k, true)
        || f.isFree(k, true)) {
      return F.NIL;
    }
    if (from.isOne() && f.isPower() && f.base().equals(k)) {
      IExpr c = engine.evaluate(F.Divide(f.exponent(), k));
      if (c.isFree(k, true)) {
        return engine.evaluate(F.Power(F.Hyperfactorial(to), c));
      }
    }
    // f(k) == B(k)/B(k+1) for one of the candidates B
    IExpr together = engine.evaluate(F.Together(f));
    IASTAppendable candidates = F.ListAlloc(4);
    candidates.append(engine.evaluate(F.Power(F.Denominator(together), F.CN1)));
    candidates.append(engine.evaluate(F.Numerator(together)));
    if (f.isTimes() && f.argSize() == 2) {
      candidates.append(f.first());
      candidates.append(f.second());
    }
    final IInteger start = (IInteger) from;
    for (IExpr b : candidates) {
      if (b.isFree(k, true) || hasZeroOrPoleFrom(b, k, start)) {
        // a zero or pole of B on the range is a factor 0/0 or a pole which the quotient steps over
        continue;
      }
      IExpr quotient = engine.evaluate(
          F.Times(f, F.subst(b, k, F.Plus(k, F.C1)), F.Power(b, F.CN1)));
      if (quotient.isOne() || engine.evaluate(F.Together(quotient)).isOne()) {
        return engine.evaluate(
            F.Divide(F.subst(b, k, from), F.subst(b, k, F.Plus(to, F.C1))));
      }
    }
    return F.NIL;
  }

  /**
   * Whether a factor or a base of a power in <code>b</code> is <code>k</code> or a sum linear in
   * <code>k</code> with an integer root <code>&gt;= from</code>; exponents aren't looked at.
   */
  private static boolean hasZeroOrPoleFrom(IExpr b, ISymbol k, IInteger from) {
    if (b.isTimes()) {
      return ((IAST) b).exists(x -> hasZeroOrPoleFrom(x, k, from));
    }
    if (b.isPower()) {
      return hasZeroOrPoleFrom(b.base(), k, from);
    }
    return hasIntegerRootFrom(b, k, from);
  }

  /**
   * Whether <code>x</code> is <code>k</code> or a sum linear in <code>k</code> with an integer root
   * <code>&gt;= from</code>.
   */
  private static boolean hasIntegerRootFrom(IExpr x, ISymbol k, IInteger from) {
    if (x.equals(k)) {
      return !from.isPositive();
    }
    if (!x.isPlus()) {
      return false;
    }
    IExpr[] linear = x.linear(k);
    if (linear == null || linear[1].isZero() || !linear[0].isFree(k, true)
        || !linear[1].isFree(k, true)) {
      return false;
    }
    IExpr root = EvalEngine.get().evaluate(F.Negate(F.Divide(linear[0], linear[1])));
    return root.isInteger() && !((IInteger) root).isLT(from);
  }

  /**
   * Append the products of the factors of the polynomial <code>p</code> in <code>k</code> over
   * <code>count</code> terms from <code>from</code> on, raised to <code>sign</code>.
   *
   * @return <code>false</code> if a factor isn't linear in <code>k</code>
   */
  private static boolean pochhammerFactors(IExpr p, ISymbol k, IInteger from, IExpr count,
      IExpr sign, IASTAppendable result, boolean[] integerRootOnRange, EvalEngine engine) {
    IExpr factors = engine.evaluate(F.FactorList(p));
    if (!factors.isList()) {
      return false;
    }
    for (IExpr pair : (IAST) factors) {
      if (!pair.isList2()) {
        return false;
      }
      IExpr factor = pair.first();
      IExpr exponent = engine.evaluate(F.Times(sign, pair.second()));
      if (!exponent.isFree(k, true)) {
        // (k-3)^k: not a rational function
        return false;
      }
      if (factor.isFree(k, true)) {
        result.append(F.Power(factor, F.Times(count, exponent)));
        continue;
      }
      IExpr[] linear = factor.linear(k);
      if (linear == null || !linear[1].isFree(k, true) || !linear[0].isFree(k, true)) {
        return false;
      }
      // c1*k + c0 == c1*(k - r)
      IExpr root = engine.evaluate(F.Negate(F.Divide(linear[0], linear[1])));
      if (root.isInteger() && !((IInteger) root).isLT(from)) {
        integerRootOnRange[0] = true;
      }
      result.append(F.Power(linear[1], F.Times(count, exponent)));
      IExpr start = engine.evaluate(F.Subtract(from, root));
      // the first term is the zero or the pole: Pochhammer(0, n) is 0 for every n >= 1
      IExpr pochhammer = start.isZero() ? F.C0
          : start.isPositive() ? F.Divide(F.Gamma(F.Plus(start, count)), F.Gamma(start))
              : F.Pochhammer(start, count);
      result.append(F.Power(pochhammer, exponent));
    }
    return true;
  }

  /**
   * Hypergeometric Term Recognition (Pochhammer Mapping & Exponential Products) * @param pK the
   * product term with iterator k (e.g. k^2 + 3k + 2 or 2^k)
   * 
   * @param k the iterator variable
   * @param lower the lower bound of the product
   * @param upper the upper bound of the product
   * @param engine the evaluation engine
   * @return the reduced form of the product or F.NIL if not reducible
   */
  public static IExpr tryClosedFormReduction(IExpr pK, IExpr k, IExpr lower, IExpr upper,
      EvalEngine engine) {
    return tryClosedFormReduction(pK, k, lower, upper, false, engine);
  }

  /**
   * Whether <code>base</code> is <code>c1*k+c0</code> with real numbers <code>c1 &lt; 0</code> and
   * <code>c0</code> and negative for <code>k == lower</code>, so for each larger <code>k</code>.
   */
  private static boolean isNegativeLinearFrom(IExpr base, IExpr k, IExpr lower) {
    if (!lower.isInteger() || !k.isVariable()) {
      return false;
    }
    final IExpr[] linear = base.linear(k);
    return linear != null && linear[1].isNegative() && linear[0].isReal()
        && linear[0].plus(linear[1].times(lower)).isNegative();
  }

  /**
   * Hypergeometric Term Recognition, see
   * {@link #tryClosedFormReduction(IExpr, IExpr, IExpr, IExpr, EvalEngine)}.
   *
   * @param pochhammerForm write the product of a linear factor as <code>Pochhammer(start, count)
   *        </code>, like WMA's <code>RSolve</code> does: <code>RSolve(a(n+1) == (n+1)*a(n), a(n),
   *        n)</code> gives <code>C(1)*Pochhammer(1,n)</code>. Otherwise like WMA's
   *        <code>Product</code>: <code>n!/2</code> and <code>Gamma(3+n)/2</code>
   */
  public static IExpr tryClosedFormReduction(IExpr pK, IExpr k, IExpr lower, IExpr upper,
      boolean pochhammerForm, EvalEngine engine) {
    if (pK.isFree(k)) {
      IExpr count = engine.evaluate(F.Simplify(F.Plus(F.Subtract(upper, lower), F.C1)));
      return engine.evaluate(F.Power(pK, count));
    }

    // 1. Intercept Exponential Products & Constant Powers
    if (pK.isPower()) {
      IExpr base = pK.base();
      IExpr exponent = pK.exponent();
      if (!base.isFree(k) && !exponent.isInteger() && isNegativeLinearFrom(base, k, lower)) {
        // (-b)^e == E^(I*Pi*e)*b^e for b > 0
        IExpr rest = tryClosedFormReduction(engine.evaluate(F.Power(F.Expand(base.negate()),
            exponent)), k, lower, upper, pochhammerForm, engine);
        IExpr phase = rest.isNIL() ? F.NIL
            : engine.evalQuiet(F.Sum(exponent, F.List(k, lower, upper)));
        return phase.isPresent() && phase.isFreeAST(S.Sum)
            ? engine.evaluate(F.Times(F.Power(F.CN1, phase), rest))
            : F.NIL;
      }
      if (!exponent.isFree(k)) {
        if (!base.isFree(k)) {
          final IExpr quotient = engine.evaluate(F.Together(base));
          final IExpr denominator = engine.evaluate(F.Denominator(quotient));
          if (!denominator.isFree(k) && lower.isInteger()) {
            // ((k+1)/k)^k == (k+1)^k/k^k for a positive numerator and denominator
            final IExpr numerator = engine.evaluate(F.Numerator(quotient));
            if (!isGreaterFrom(numerator, F.C0, k, (IInteger) lower, engine)
                || !isGreaterFrom(denominator, F.C0, k, (IInteger) lower, engine)) {
              return F.NIL;
            }
            final IExpr upperPart = tryClosedFormReduction(
                engine.evaluate(F.Power(numerator, exponent)), k, lower, upper, pochhammerForm,
                engine);
            final IExpr lowerPart = upperPart.isNIL() ? F.NIL
                : tryClosedFormReduction(engine.evaluate(F.Power(denominator, exponent)), k, lower,
                    upper, pochhammerForm, engine);
            if (lowerPart.isNIL()) {
              return F.NIL;
            }
            final IExpr powers = engine.evaluate(F.Divide(upperPart, lowerPart));
            // Hyperfactorial(n+1)/Hyperfactorial(n) == (n+1)^(n+1)
            return upper.isSymbol() && !powers.isFree(S.Hyperfactorial, true)
                ? Limit.alignIntegerShiftedGammas(powers, (ISymbol) upper, engine).orElse(powers)
                : powers;
          }
          // k^k: a base of the index is no constant of the product of the powers
          return hyperfactorialProduct(base, exponent, k, lower, upper, pochhammerForm, engine);
        }
        // Exponential product: base^f(k) -> base^Sum(f(k))
        IExpr sum = engine.evalQuiet(F.Sum(exponent, F.List(k, lower, upper)));
        if (sum.isPresent() && !sum.isAST(S.Sum)) {
          return engine.evaluate(F.Power(base, sum));
        }
      } else {
        // Constant power: f(k)^p -> Product(f(k))^p
        IExpr baseProd = tryClosedFormReduction(base, k, lower, upper, pochhammerForm, engine);
        if (baseProd.isPresent()) {
          return engine.evaluate(F.Power(baseProd, exponent));
        }
      }
    }

    // Gamma, factorials, Pochhammer and Binomial of the index; doubling products
    IExpr special = specialFactorProduct(pK, k, lower, upper, pochhammerForm, engine);
    if (special.isPresent()) {
      return special;
    }

    // 2. Intercept already-factored terms (e.g. (k + 1/2) * (k + 3/2)); a linear 2*k is a single
    // factor below
    if (pK.isTimes() && !isLinearIn(pK, F.list(k, lower, upper), engine)) {
      IASTAppendable res = F.TimesAlloc(pK.argSize());
      for (IExpr arg : (IAST) pK) {
        IExpr termProd = tryClosedFormReduction(arg, k, lower, upper, pochhammerForm, engine);
        if (!termProd.isPresent()) {
          return F.NIL;
        }
        res.append(termProd);
      }
      return engine.evaluate(res);
    }

    // 3. Strict Linear Coefficient Extraction
    IExpr A = engine.evaluate(F.Coefficient(pK, k));
    IExpr B = engine.evaluate(F.Expand(F.Subtract(pK, F.Times(A, k))));
    IExpr check = engine.evaluate(F.ExpandAll(F.Subtract(pK, F.Plus(F.Times(A, k), B))));

    // A and B must strictly be free of the iterator K!
    if (check.isZero() && !A.isZero() && A.isFree(k) && B.isFree(k)) {
      IExpr root = engine.evaluate(F.Divide(B, A));
      IExpr count = engine.evaluate(F.Simplify(F.Plus(F.Subtract(upper, lower), F.C1)));
      IExpr startVal = engine.evaluate(F.Simplify(F.Plus(lower, root)));

      // If the very first term in the sequence evaluates to 0, the entire product is trivially 0.
      if (startVal.isZero()) {
        return F.C0;
      }

      IExpr poch;
      if (pochhammerForm && startVal.isInteger() && startVal.isPositive()) {
        poch = F.Pochhammer(startVal, count);
      } else if (!(A.isOne() && B.isZero()) && startVal.isInteger() && startVal.isPositive()) {
        // like WMA only the bare iterator gives a factorial, Product(k, {k,3,n}) == n!/2, a
        // shifted or scaled factor gives Gamma: Product(k+2, {k,1,n}) == Gamma(3+n)/2 and
        // Product(2*k, {k,1,n}) == 2^n*Gamma(1+n)
        poch = engine.evaluate(F.Divide(F.Gamma(F.Plus(count, startVal)), F.Gamma(startVal)));
      } else if (startVal.isOne()) {
        // Pochhammer(1, count) is strictly Factorial(count)
        poch = F.Factorial(count);
      } else if (startVal.isInteger() && startVal.greaterThan(F.C0).isTrue()) {
        IExpr m = startVal;
        // Pochhammer(m, count) mapped to (count + m - 1)! / (m - 1)!
        IExpr num = F.Factorial(F.Subtract(F.Plus(count, m), F.C1));
        IExpr den = engine.evaluate(F.Factorial(F.Subtract(m, F.C1)));
        poch = engine.evaluate(F.Divide(num, den));
      } else if (startVal.isNumber() && !startVal.isInteger()) {
        // Return Gamma ratio for numeric fractional or complex shifts
        IExpr num = F.Gamma(F.Plus(startVal, count));
        IExpr den = F.Gamma(startVal);
        poch = engine.evaluate(F.Divide(num, den));
      } else {
        // Keep Pochhammer for symbolic shift or non-positive integers
        poch = F.Pochhammer(startVal, count);
      }

      if (A.isOne()) {
        return poch;
      }
      return engine.evaluate(F.Times(F.Power(A, count), poch));
    }

    // 4. Try factoring generic polynomials (e.g. k^2 + 3k + 2 -> (k+1)*(k+2))
    IExpr factored = engine.evaluate(F.Factor(pK));
    if (!factored.equals(pK) && factored.isTimes()) {
      IASTAppendable res = F.TimesAlloc(factored.argSize());
      for (IExpr arg : (IAST) factored) {
        IExpr termProd = tryClosedFormReduction(arg, k, lower, upper, pochhammerForm, engine);
        if (!termProd.isPresent()) {
          return F.NIL;
        }
        res.append(termProd);
      }
      return engine.evaluate(res);
    }

    // 5. A polynomial which is irreducible over the rationals (e.g. k^2 + 2k + 2): split it over
    // its exact complex roots
    return polynomialRootProduct(pK, k, lower, upper, engine);
  }

  /**
   * If the closed form of a product contains <code>Gamma</code> factors (the roots of a polynomial
   * factor aren't rational), write its factorials as <code>Gamma</code> too, like WMA:
   * <code>Product(1+1/(i+1)^2, {i,1,n})</code> contains <code>1/Gamma(2+n)^2</code> and not
   * <code>1/((1+n)!)^2</code>. A product of linear factors keeps its factorials:
   * <code>Product(k, {k,3,n}) == n!/2</code>.
   */
  private static IExpr factorialsToGamma(IExpr closedForm, EvalEngine engine) {
    if (!closedForm.has(S.Gamma, true) || !closedForm.has(S.Factorial, true)) {
      return closedForm;
    }
    IExpr gammaForm = closedForm
        .replaceAll(e -> e.isAST(S.Factorial, 2) ? F.Gamma(F.Plus(F.C1, e.first())) : F.NIL);
    return gammaForm.isPresent() ? engine.evaluate(gammaForm) : closedForm;
  }

  /**
   * Is <code>factor</code> linear in the variable of the <code>iterator</code>? A linear factor
   * like <code>2*k</code> isn't split into <code>Product(2)*Product(k)</code>, like WMA it gives
   * <code>2^n*Gamma(1+n)</code> and not <code>2^n*n!</code>.
   */
  private static boolean isLinearIn(IExpr factor, IExpr iterator, EvalEngine engine) {
    IExpr k = iterator.isList() && iterator.argSize() >= 2 ? iterator.first() : F.NIL;
    if (!k.isSymbol() || !factor.isPolynomial(F.list(k))) {
      return false;
    }
    return engine.evaluate(F.Exponent(factor, k)).isOne();
  }

  /** Polynomials of higher degree have roots which aren't given by radicals. */
  private static final int MAX_ROOT_PRODUCT_DEGREE = 4;

  /**
   * <code>Product((1 + m(k))^s, {k, from, Infinity})</code> for a geometric term <code>m</code>
   * with the ratio <code>r = m(k+1)/m(k)</code> free of <code>k</code> and an integer
   * <code>s</code> free of <code>k</code>: <code>QPochhammer(-m(from), r)^s</code>. A number
   * <code>r</code> has to be inside the unit circle, where the product converges. Up to a finite
   * <code>upper</code> the product is <code>QPochhammer(-m(from), r, upper-from+1)^s</code> for
   * every <code>r</code>.
   *
   * @param upper the upper bound, {@link F#NIL} for <code>Infinity</code>
   * @return {@link F#NIL} if the term isn't of this form
   */
  private static @AllowNIL IExpr qPochhammerProduct(IExpr term, ISymbol k, IExpr from, IExpr upper,
      EvalEngine engine) {
    if (upper.isNIL() ? !from.isInteger() : !from.isFree(k) || !upper.isFree(k)) {
      return F.NIL;
    }
    if (term.isTimes()) {
      // a product of such factors is the product of their q-products, each of them converges
      IAST times = (IAST) term;
      IASTAppendable result = F.TimesAlloc(times.argSize());
      for (int i = 1; i <= times.argSize(); i++) {
        IExpr factor = qPochhammerProduct(times.get(i), k, from, upper, engine);
        if (factor.isNIL()) {
          return F.NIL;
        }
        result.append(factor);
      }
      return engine.evaluate(result);
    }
    IExpr base = term;
    IExpr exponent = F.C1;
    if (term.isPower() && term.exponent().isInteger()) {
      base = term.base();
      exponent = term.exponent();
    }
    if (!base.isPlus()) {
      return F.NIL;
    }
    IExpr m = engine.evaluate(F.Subtract(base, F.C1));
    if (m.isFree(k) || m.isPlus()) {
      return F.NIL;
    }
    // m(k+1)/m(k) with expanded exponents, so that t^(2*(k+1))/t^(2*k) becomes t^2; powers of the
    // same base are merged without assumptions, z^(a+b) == z^a*z^b for every z
    IExpr ratio =
        engine.evaluate(F.ExpandAll(F.Divide(F.subst(m, k, F.Plus(k, F.C1)), m)));
    if (!ratio.isFree(k) || ratio.isZero() || ratio.isOne()) {
      return F.NIL;
    }
    IExpr a = engine.evaluate(F.Negate(F.subst(m, k, from)));
    if (a.isOne() && upper.isNIL()) {
      // the first factor 1 + m(from) is 0
      return F.C0;
    }
    if (upper.isPresent()) {
      IExpr count = engine.evaluate(F.Plus(F.Subtract(upper, from), F.C1));
      if (a.isOne() && count.isInteger() && count.isPositive()) {
        // the first factor is 0; a symbolic count may be 0, the empty product is 1
        return F.C0;
      }
      return engine.evaluate(F.Power(F.ternaryAST3(S.QPochhammer, a, ratio, count), exponent));
    }
    final IExpr isInside = F.Less(F.Abs(ratio), F.C1);
    if (ratio.isNumericFunction(true) ? !engine.evalQuiet(isInside).isTrue()
        : hasAssumptions() && engine.evalQuiet(F.Refine(isInside)).isFalse()) {
      return F.NIL;
    }
    return engine.evaluate(F.Power(F.binaryAST2(S.QPochhammer, a, ratio), exponent));
  }

  /**
   * <code>Product(R(g^(-k)), {k, from, Infinity})</code> for a rational function <code>R</code>
   * with <code>R(0) == 1</code>, whose numerator and denominator have factors
   * <code>1+c*t^n</code> only: such a factor gives
   * <code>QPochhammer(-c*g^(-n*from), g^(-n))</code>. An example is <code>2^k/(2^k+1)</code>, which
   * is <code>1/(1+2^(-k))</code>.
   *
   * @return {@link F#NIL} if the term isn't of this form or a factor of the denominator vanishes
   */
  private static @AllowNIL IExpr geometricQuotientProduct(IExpr term, ISymbol k, IExpr from,
      EvalEngine engine) {
    if (!from.isInteger()) {
      return F.NIL;
    }
    // the ratios b^p of the powers b^(p*k+q)
    final List<IExpr> ratios = new ArrayList<>();
    if (!geometricRatios(term, k, ratios, engine) || ratios.isEmpty()) {
      return F.NIL;
    }
    IExpr g = F.NIL;
    double smallest = Double.POSITIVE_INFINITY;
    for (IExpr ratio : ratios) {
      final double size = Math.abs(Math.log(ratio.evalf()));
      if (size < smallest) {
        smallest = size;
        g = ratio;
      }
    }
    if (g.evalf() < 1.0) {
      g = engine.evaluate(F.Power(g, F.CN1));
    }
    final IExpr generator = g;
    if (!isShortPower(g, from)) {
      return F.NIL;
    }
    final ISymbol t = F.Dummy("t");
    final boolean[] failed = new boolean[1];
    final IExpr substituted = F.subst(term, x -> {
      if (x.isPower() && x.base().isFree(k) && !x.exponent().isFree(k)) {
        final IExpr offset = engine.evaluate(F.subst(x.exponent(), k, F.C0));
        final IExpr slope = engine.evaluate(F.D(x.exponent(), k));
        if (offset.isInteger() && !isShortPower(x.base(), offset)) {
          failed[0] = true;
          return F.NIL;
        }
        final IExpr ratio = engine.evaluate(F.Power(x.base(), slope));
        final long n = Math.round(Math.log(ratio.evalf()) / Math.log(generator.evalf()));
        if (!engine.evaluate(F.Power(generator, F.ZZ(n))).equals(ratio)) {
          failed[0] = true;
        }
        return engine.evaluate(F.Times(F.Power(x.base(), offset), F.Power(t, F.ZZ(-n))));
      }
      return F.NIL;
    });
    if (failed[0] || !substituted.isFree(k)) {
      return F.NIL;
    }
    final IExpr together = engine.evaluate(F.Together(substituted));
    final IExpr[] parts =
        {engine.evaluate(F.Numerator(together)), engine.evaluate(F.Denominator(together))};
    if (!parts[0].isPolynomial(t) || !parts[1].isPolynomial(t)
        || !engine.evaluate(F.Subtract(F.subst(parts[0], t, F.C0), F.subst(parts[1], t, F.C0)))
            .isZero()) {
      return F.NIL;
    }
    final IASTAppendable result = F.TimesAlloc(4);
    boolean isZero = false;
    for (int i = 0; i < 2; i++) {
      final IExpr factorList = engine.evaluate(F.FactorList(parts[i]));
      if (!factorList.isList()) {
        return F.NIL;
      }
      for (IExpr entry : (IAST) factorList) {
        final IExpr factor = entry.first();
        if (factor.isFree(t)) {
          continue;
        }
        final IExpr constant = engine.evaluate(F.subst(factor, t, F.C0));
        final IExpr power = engine.evaluate(F.Divide(F.Subtract(factor, constant), constant));
        final IExpr n = engine.evaluate(F.Exponent(factor, t));
        final IExpr c = constant.isZero() ? S.Indeterminate
            : engine.evaluate(F.Expand(F.Times(power, F.Power(t, F.Negate(n)))));
        if (!c.isFree(t) || !c.isNumericFunction(true)) {
          return F.NIL;
        }
        final IExpr r = engine.evaluate(F.Power(generator, F.Negate(n)));
        if (!isShortPower(r, from)) {
          return F.NIL;
        }
        final IExpr first = engine.evaluate(F.Times(F.CN1, c, F.Power(r, from)));
        if (hasZeroFactor(first, r, engine)) {
          if (i == 1) {
            return F.NIL;
          }
          isZero = true;
          continue;
        }
        result.append(F.Power(F.binaryAST2(S.QPochhammer, first, r),
            i == 0 ? entry.second() : F.Negate(entry.second())));
      }
    }
    return isZero ? F.C0 : engine.evaluate(result);
  }

  /** The most bits of an exact power in {@link #geometricQuotientProduct}. */
  private static final long MAX_POWER_BITS = 20_000L;

  /** Whether the power of a rational <code>base</code> has a moderate number of digits. */
  private static boolean isShortPower(IExpr base, IExpr exponent) {
    final int n = exponent.toIntDefault();
    if (F.isNotPresent(n) || !base.isRational()) {
      return false;
    }
    final IRational b = (IRational) base;
    final long bits =
        Math.max(b.toBigNumerator().bitLength(), b.toBigDenominator().bitLength());
    return Math.abs((long) n) * bits <= MAX_POWER_BITS;
  }

  /** Whether one of the factors <code>1-a*r^j</code> of <code>QPochhammer(a, r)</code> is 0. */
  private static boolean hasZeroFactor(IExpr a, IExpr r, EvalEngine engine) {
    if (!a.isPositiveResult()) {
      return false;
    }
    final long j = Math.round(-Math.log(a.evalf()) / Math.log(r.evalf()));
    return j >= 0
        && engine.evaluate(F.Subtract(F.Times(a, F.Power(r, F.ZZ(j))), F.C1)).isZero();
  }

  /**
   * Collect the values <code>b^p</code> of the powers <code>b^(p*k+q)</code> in <code>expr</code>
   * with a positive rational <code>b</code> and an integer <code>p</code>.
   *
   * @return <code>false</code> if <code>k</code> occurs in another place
   */
  private static boolean geometricRatios(IExpr expr, ISymbol k, List<IExpr> ratios,
      EvalEngine engine) {
    if (expr.isFree(k)) {
      return true;
    }
    if (expr.isPower() && !expr.exponent().isFree(k)) {
      final IExpr slope = engine.evaluate(F.D(expr.exponent(), k));
      if (!expr.base().isRational() || !expr.base().isPositive() || expr.base().isOne()
          || !slope.isInteger() || slope.isZero()) {
        return false;
      }
      if (!isShortPower(expr.base(), slope)) {
        return false;
      }
      final IExpr ratio = engine.evaluate(F.Power(expr.base(), slope));
      if (!Double.isFinite(ratio.evalf()) || ratio.evalf() == 0.0) {
        return false;
      }
      ratios.add(ratio);
      return true;
    }
    if (!expr.isPlus() && !expr.isTimes() && !expr.isPower()) {
      return false;
    }
    for (IExpr arg : (IAST) expr) {
      if (!geometricRatios(arg, k, ratios, engine)) {
        return false;
      }
    }
    return true;
  }

  /**
   * <code>Product(R(k), {k, from, Infinity})</code> for a rational function
   * <code>R(k) = (k-a1)*...*(k-ad) / ((k-b1)*...*(k-bd))</code> with numeric roots of the same sum
   * (otherwise the partial products tend to <code>0</code> or diverge):
   *
   * <pre>
   * Product(Gamma(from-bj), {j, 1, d}) / Product(Gamma(from-aj), {j, 1, d})
   * </pre>
   *
   * @return {@link F#NIL} if <code>R</code> isn't of this form, a root can't be found exactly or a
   *         factor of the denominator vanishes in the range
   */
  private static @AllowNIL IExpr infiniteRationalProduct(IExpr term, ISymbol k, IExpr from,
      EvalEngine engine) {
    if (!from.isInteger()) {
      return F.NIL;
    }
    try {
      IExpr together = engine.evaluate(F.Together(term));
      IExpr numerator = engine.evaluate(F.Numerator(together));
      IExpr denominator = engine.evaluate(F.Denominator(together));
      if (denominator.isFree(k) || !numerator.isPolynomial(F.list(k))
          || !denominator.isPolynomial(F.list(k))) {
        return F.NIL;
      }
      IExpr degree = engine.evaluate(F.Exponent(numerator, k));
      IExpr denominatorDegree = engine.evaluate(F.Exponent(denominator, k));
      if (!degree.isInteger() || !denominatorDegree.isInteger()) {
        return F.NIL;
      }
      if (!degree.equals(denominatorDegree)) {
        return divergentProduct(numerator, denominator, k, from, engine);
      }
      IExpr previous = engine.evaluate(F.Subtract(degree, F.C1));
      // equal leading coefficients and equal sums of the roots
      IExpr leadingNumerator = engine.evaluate(F.Coefficient(numerator, k, degree));
      IExpr leadingDenominator = engine.evaluate(F.Coefficient(denominator, k, degree));
      IExpr ratio = engine.evaluate(F.Subtract(
          F.Divide(F.Coefficient(numerator, k, previous), leadingNumerator),
          F.Divide(F.Coefficient(denominator, k, previous), leadingDenominator)));
      if (!engine.evaluate(F.Together(F.Subtract(leadingNumerator, leadingDenominator))).isZero()
          || !isZeroUnderAssumptions(engine.evaluate(F.Together(ratio)), engine)) {
        return divergentProduct(numerator, denominator, k, from, engine);
      }
      IASTAppendable numeratorStarts = F.ListAlloc();
      IASTAppendable denominatorStarts = F.ListAlloc();
      int zeroFactor = rootStarts(numerator, k, from, numeratorStarts, engine);
      if (zeroFactor < 0) {
        return F.NIL;
      }
      if (rootStarts(denominator, k, from, denominatorStarts, engine) != 0) {
        // a vanishing factor of the denominator, or roots which aren't known
        return F.NIL;
      }
      if (zeroFactor > 0) {
        return F.C0;
      }
      IExpr result = engine.evaluate(F.Divide(gammaProduct(denominatorStarts, true, engine),
          gammaProduct(numeratorStarts, true, engine)));
      IExpr simplified = engine.evalQuiet(F.TimeConstrained(F.Simplify(result),
          F.ZZ(LIMIT_SECONDS)));
      if (simplified.isPresent() && simplified != S.$Aborted) {
        if (!simplified.isFreeAST(S.Gamma) && !simplified.isNumericFunction(true)) {
          // Gamma(a+1)^2/(Gamma(a)*Gamma(a+2)) is a rational function of the parameter a
          final IExpr expanded = engine.evalQuiet(F.FunctionExpand(simplified));
          return expanded.isFreeAST(S.Gamma) ? engine.evaluate(F.Together(expanded)) : simplified;
        }
        return simplified;
      }
      return result;
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return F.NIL;
    }
  }

  /**
   * Append <code>from - r</code> for each root <code>r</code> of the polynomial <code>p</code> in
   * <code>k</code>, as often as its multiplicity.
   *
   * @return <code>-1</code> if a root can't be found exactly, <code>1</code> if a root is an
   *         integer <code>&gt;= from</code> (a factor of the product vanishes), <code>0</code>
   *         otherwise
   */
  private static int rootStarts(IExpr p, ISymbol k, IExpr from, IASTAppendable starts,
      EvalEngine engine) {
    IExpr factorList = engine.evaluate(F.FactorList(p));
    if (!factorList.isList()) {
      return -1;
    }
    int result = 0;
    for (IExpr factorPower : (IAST) factorList) {
      if (!factorPower.isList2()) {
        return -1;
      }
      IExpr factor = factorPower.first();
      int multiplicity = factorPower.second().toIntDefault();
      if (factor.isFree(k)) {
        continue;
      }
      int factorDegree = engine.evaluate(F.Exponent(factor, k)).toIntDefault();
      if (multiplicity <= 0 || factorDegree <= 0 || factorDegree > MAX_ROOT_PRODUCT_DEGREE) {
        return -1;
      }
      IExpr solved = engine.evalQuiet(F.SolveDistinct(F.Equal(factor, F.C0), k));
      if (!solved.isList() || ((IAST) solved).argSize() != factorDegree) {
        return -1;
      }
      for (IExpr solution : (IAST) solved) {
        if (!solution.isList1() || !solution.first().isRule()
            || !solution.first().first().equals(k)) {
          return -1;
        }
        IExpr root = solution.first().second();
        if (!root.isFree(k) || !root.isFree(h -> h == S.Root || h == S.RootSum, true)
            || root.isAST(S.ConditionalExpression)) {
          return -1;
        }
        if (root.isNumericFunction(true)) {
          // Solve returns (-1)^(2/3); the real and imaginary parts are needed for the reflection
          root = engine.evaluate(F.Expand(F.ComplexExpand(root)));
        } else if (factorDegree <= 2) {
          // a root with parameters, I*Sqrt(a) for k^2+a; the formulas of higher degrees are too
          // large to be of use
          root = engine.evaluate(F.Expand(root));
        } else {
          return -1;
        }
        IExpr start = engine.evaluate(F.Subtract(from, root));
        if (start.isInteger() && !start.isPositive()) {
          result = 1;
        }
        for (int i = 0; i < multiplicity; i++) {
          starts.append(start);
        }
      }
    }
    return result;
  }

  /**
   * <code>Product(p(k), {k, lower, upper})</code> for a polynomial <code>p(k) = c*(k-r1)*...*(k-rd)
   * </code> with exact (possibly complex) roots <code>rj</code>:
   *
   * <pre>
   * c^(upper-lower+1) * Product(Gamma(upper+1-rj) / Gamma(lower-rj), {j, 1, d})
   * </pre>
   *
   * The constant denominators of pairs of roots whose sum is an integer are combined with the
   * reflection formula, e.g. <code>Gamma(2-I)*Gamma(2+I) == 2*Pi/Sinh(Pi)</code>.
   *
   * @return {@link F#NIL} if <code>p</code> isn't such a polynomial, a root can't be found exactly
   *         or a factor of the product is zero
   */
  private static @AllowNIL IExpr polynomialRootProduct(IExpr p, IExpr k, IExpr lower, IExpr upper,
      EvalEngine engine) {
    if (!k.isSymbol() || !p.isPolynomial(F.list(k)) || !lower.isFree(k)) {
      return F.NIL;
    }
    IExpr degreeExpr = engine.evaluate(F.Exponent(p, k));
    if (!degreeExpr.isInteger()) {
      return F.NIL;
    }
    int degree = degreeExpr.toIntDefault();
    if (degree < 2 || degree > MAX_ROOT_PRODUCT_DEGREE) {
      return F.NIL;
    }
    IExpr leadingCoefficient = engine.evaluate(F.Coefficient(p, k, degreeExpr));
    IASTAppendable gammaArgs = F.ListAlloc(degree);
    if (rootStarts(p, (ISymbol) k, lower, gammaArgs, engine) != 0) {
      // a root which isn't known, or Gamma(lower - root) is singular: the integer root is inside
      // the range
      return F.NIL;
    }
    IASTAppendable numerator = F.TimesAlloc(degree + 1);
    // Gamma(upper + 1 - root) == Gamma(count + start), count = upper - lower + 1
    IExpr shift = engine.evaluate(F.Plus(F.Subtract(upper, lower), F.C1));
    if (!gammaArgs.forAll(s -> s.isNumericFunction(true))) {
      // a symbolic lower bound or roots with parameters: Pochhammer(start, count) is defined for
      // every start, Gamma(start) may be a pole
      for (IExpr start : gammaArgs) {
        numerator.append(F.Pochhammer(start, shift));
      }
      numerator.append(F.Power(leadingCoefficient, shift));
      return engine.evaluate(numerator);
    }
    for (IExpr start : gammaArgs) {
      numerator.append(F.Gamma(F.Plus(shift, start)));
    }
    numerator.append(F.Power(leadingCoefficient, shift));
    IExpr denominator = gammaProduct(gammaArgs, engine);
    return engine.evaluate(F.Divide(numerator, denominator));
  }

  /**
   * The product of <code>Gamma(s)</code> for the arguments <code>s</code> in <code>args</code>. Two
   * arguments <code>c+z, c-z</code> with a positive <code>c</code> which is an integer or a half
   * integer are combined with the reflection formula (<code>m</code> is a non negative integer):
   *
   * <pre>
   * Gamma(m+z)*Gamma(m-z) == Pi*z/Sin(Pi*z) * Product(j^2-z^2, {j, 1, m-1})
   * Gamma(m+1/2+z)*Gamma(m+1/2-z) == Pi/Cos(Pi*z) * Product((j+1/2)^2-z^2, {j, 0, m-1})
   * </pre>
   */
  private static IExpr gammaProduct(IAST args, EvalEngine engine) {
    return gammaProduct(args, false, engine);
  }

  /**
   * See {@link #gammaProduct(IAST, EvalEngine)}.
   *
   * @param rationalShifts combine also <code>c+z, c-z</code> with a rational <code>z</code>
   */
  private static IExpr gammaProduct(IAST args, boolean rationalShifts, EvalEngine engine) {
    IASTAppendable result = F.TimesAlloc(args.argSize());
    boolean[] used = new boolean[args.size()];
    for (int i = 1; i < args.size(); i++) {
      if (used[i]) {
        continue;
      }
      IExpr s1 = args.get(i);
      IExpr paired = F.NIL;
      for (int j = i + 1; j < args.size() && paired.isNIL(); j++) {
        if (!used[j]) {
          paired = reflectionPair(s1, args.get(j), rationalShifts, engine);
          if (paired.isPresent()) {
            used[j] = true;
          }
        }
      }
      result.append(paired.isPresent() ? paired : F.Gamma(s1));
    }
    return engine.evaluate(result.oneIdentity1());
  }

  /**
   * <code>Gamma(s1)*Gamma(s2)</code> by the reflection formula, if <code>s1 == c+z</code> and
   * <code>s2 == c-z</code> for a positive integer <code>2*c</code> and a <code>z</code> where both
   * Gammas are finite. Like WMA also for a real <code>z</code>:
   * <code>Gamma(2-Sqrt(2))*Gamma(2+Sqrt(2)) == -Sqrt(2)*Pi/Sin(Sqrt(2)*Pi)</code>.
   *
   * @param rationalShifts allow a rational <code>z</code>
   * @return {@link F#NIL} if the arguments aren't of this form
   */
  private static IExpr reflectionPair(IExpr s1, IExpr s2, boolean rationalShifts,
      EvalEngine engine) {
    IExpr twoC = engine.evaluate(F.Plus(s1, s2));
    if (!twoC.isInteger() || !twoC.isPositive()) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Times(F.C1D2, twoC));
    IExpr z = engine.evaluate(F.Expand(F.Subtract(s1, c)));
    if ((z.isRational() && (!rationalShifts || z.isInteger()))
        || (!rationalShifts && !z.isNumericFunction(true))) {
      // a rational z belongs to linear factors, which are multiplied elsewhere; a symbolic z only
      // in the constant of an infinite product, Gamma(1/2+x)*Gamma(1/2-x) == Pi/Cos(Pi*x)
      return F.NIL;
    }
    int twoCInt = twoC.toIntDefault();
    if (twoCInt <= 0 || twoCInt > 200) {
      return F.NIL;
    }
    IASTAppendable result = F.TimesAlloc(twoCInt / 2 + 2);
    IExpr zSquared = F.Sqr(z);
    if (twoCInt % 2 == 0) {
      // Gamma(m+z)*Gamma(m-z) == Pi*z/Sin(Pi*z) * Product(j^2-z^2, {j, 1, m-1})
      int m = twoCInt / 2;
      IExpr sin = engine.evaluate(F.Sin(F.Times(S.Pi, z)));
      if (sin.isZero()) {
        return F.NIL;
      }
      result.append(F.Divide(F.Times(S.Pi, z), sin));
      for (int j = 1; j < m; j++) {
        result.append(F.Subtract(F.ZZ(j * j), zSquared));
      }
    } else {
      // Gamma(m+1/2+z)*Gamma(m+1/2-z) == Pi/Cos(Pi*z) * Product((j+1/2)^2-z^2, {j, 0, m-1})
      int m = twoCInt / 2;
      IExpr cos = engine.evaluate(F.Cos(F.Times(S.Pi, z)));
      if (cos.isZero()) {
        return F.NIL;
      }
      result.append(F.Divide(S.Pi, cos));
      for (int j = 0; j < m; j++) {
        result.append(F.Subtract(F.Sqr(F.Plus(F.ZZ(j), F.C1D2)), zSquared));
      }
    }
    return engine.evaluate(result);
  }

  /** Whether <code>f</code> is a rational function of <code>k</code> with other variables. */
  private static boolean isRationalWithParameters(IExpr f, ISymbol k, EvalEngine engine) {
    IExpr together = engine.evaluate(F.Together(f));
    return !engine.evaluate(F.Variables(together)).equals(F.list(k))
        && engine.evaluate(F.Numerator(together)).isPolynomial(F.list(k))
        && engine.evaluate(F.Denominator(together)).isPolynomial(F.list(k));
  }

  /** Values of the parameters when a closed form is compared with partial products. */
  private static final IExpr[] PARAMETER_VALUES = {F.QQ(2, 7), F.QQ(3, 11), F.QQ(5, 13),
      F.QQ(7, 17), F.QQ(11, 19), F.QQ(13, 23), F.QQ(17, 29), F.QQ(19, 31)};

  /** The time one comparison of a closed form with a partial product may take. */
  private static final long PARTIAL_PRODUCT_MILLIS = 2000L;

  /**
   * Whether <code>closedForm</code>, the product of <code>f</code> from <code>from</code> to
   * <code>to</code>, agrees with the products multiplied out for the first three values of
   * <code>to</code>, with fixed rational values of the parameters. The bound is <code>c*s+d</code>
   * with integers <code>c &gt; 0</code>, <code>d</code> and one symbol <code>s</code>.
   *
   * @return <code>false</code> only if a value differs; <code>true</code> also if the bound isn't
   *         of this kind or the values aren't numbers
   */
  private static boolean agreesWithPartialProducts(IExpr closedForm, IExpr f, ISymbol k,
      IExpr from, IExpr to, EvalEngine engine) {
    if (!from.isInteger() || to.isInfinity()) {
      return true;
    }
    IAST toSymbols = new VariablesSet(to).getVarList();
    if (toSymbols.argSize() != 1 || !toSymbols.arg1().isSymbol() || toSymbols.arg1().equals(k)) {
      // Product(k^p, {k, 1, k-1}): the bound is the outer k, which can't be told apart here
      return true;
    }
    final ISymbol s = (ISymbol) toSymbols.arg1();
    IExpr[] linear = to.linear(s);
    if (linear == null || !linear[0].isInteger() || !linear[1].isInteger()
        || !linear[1].isPositive()) {
      return true;
    }
    IExpr first = engine.evaluate(F.Ceiling(F.Divide(F.Subtract(from, linear[0]), linear[1])));
    if (!first.isInteger()) {
      return true;
    }
    IASTAppendable parameterRules = F.ListAlloc();
    int p = 0;
    for (IExpr v : new VariablesSet(F.List(f, closedForm)).getVarList()) {
      if (v.equals(k) || v.equals(s)) {
        continue;
      }
      if (p >= PARAMETER_VALUES.length) {
        return true;
      }
      parameterRules.append(F.Rule(v, PARAMETER_VALUES[p++]));
    }
    final IExpr term = parameterRules.argSize() == 0 ? f : f.replaceAll(parameterRules).orElse(f);
    final IExpr form = parameterRules.argSize() == 0 ? closedForm
        : closedForm.replaceAll(parameterRules).orElse(closedForm);
    final long millis =
        org.matheclipse.core.basic.MachineProfile.millis(PARTIAL_PRODUCT_MILLIS);
    for (int i = 0; i < 3; i++) {
      final IInteger value = ((IInteger) first).add(F.ZZ(i));
      final IExpr bound = engine.evaluate(F.subst(to, s, value));
      IExpr expected = TimeLimits.callOrNil(engine, () -> engine.evalQuiet(F.N(
          engine.evalQuiet(F.Product(F.subst(term, s, value), F.List(k, from, bound))),
          F.ZZ(30))), millis);
      IExpr actual = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.N(engine.evalQuiet(F.subst(form, s, value)), F.ZZ(30))),
          millis);
      if (expected.isNumber() && actual.isPresent()
          && (actual.isDirectedInfinity() || actual.isIndeterminate())) {
        // a closed form with a pole or 0/0 where the product is a number
        return false;
      }
      if (expected.isNIL() || actual.isNIL() || !expected.isNumber() || !actual.isNumber()) {
        // a pole or a value which isn't to be had: no evidence either way
        continue;
      }
      double scale = engine.evalQuiet(F.Abs(expected)).evalfNaN();
      double difference = engine.evalQuiet(F.Abs(F.Subtract(actual, expected))).evalfNaN();
      if (!Double.isNaN(scale) && !Double.isNaN(difference)
          && difference > 1.0e-15 * Math.max(1.0, scale)) {
        return false;
      }
    }
    return true;
  }

  /**
   * Whether a <code>Gamma</code>, <code>Pochhammer</code> or similar function in
   * <code>expr</code> has an infinite argument: the upper bound <code>Infinity</code> put into a
   * finite closed form, <code>Pochhammer(1+a, Infinity)</code>, isn't the limit.
   */
  private static boolean hasInfiniteSpecialArgument(IExpr expr) {
    return !expr.isFree(x -> (x.isAST(S.Pochhammer) || x.isAST(S.Gamma) || x.isAST(S.Factorial)
        || x.isAST(S.BarnesG) || x.isAST(S.Hyperfactorial) || x.isAST(S.QPochhammer))
        && !((IAST) x).isFree(y -> y.isDirectedInfinity(), true), true);
  }

  /**
   * The largest integer <code>s</code> for which <code>Gamma(s*k+a)</code> is split into
   * <code>s</code> Gamma functions of <code>k</code>, and the largest number of terms of a sum
   * <code>1+m+m^2+...</code>.
   */
  private static final int MAX_GAMMA_SLOPE = 6;

  /** The largest shift between the factors which {@link #shiftTelescopingProduct} pairs. */
  private static final int MAX_TELESCOPING_SHIFT = 16;

  /**
   * <code>Product(f, {k, a, n})</code> for a rational function <code>f</code> with irreducible
   * factors <code>p</code> of the numerator and <code>q</code> of the denominator of degree 2 or
   * more with <code>p(k) == c*q(k+j)</code> for an integer <code>j</code>: the quotients
   * <code>q(k+j)/q(k)</code> cancel but for <code>2*|j|</code> of them,
   * <code>Product(((k+2)^2+1)/(k^2+1), {k,1,n}) == ((n+1)^2+1)*((n+2)^2+1)/10</code>. Such a
   * <code>q</code> has no rational root, so no factor of the product vanishes. The other factors
   * are multiplied by <code>Product</code>.
   *
   * @return {@link F#NIL} if no factors are paired, or the other factors have no closed form
   */
  private static @AllowNIL IExpr shiftTelescopingProduct(IExpr f, ISymbol k, IExpr from, IExpr to,
      EvalEngine engine) {
    if (from.isNumber() && !from.isInteger() || !from.isFree(k, true) || to.isNumber()
        || to.isInfinity() || !to.isFree(k, true) || f.isFree(k, true)) {
      return F.NIL;
    }
    IExpr together = engine.evaluate(F.Together(f));
    IExpr numerator = engine.evaluate(F.Numerator(together));
    IExpr denominator = engine.evaluate(F.Denominator(together));
    if (numerator.isFree(k) || denominator.isFree(k) || !numerator.isPolynomial(F.list(k))
        || !denominator.isPolynomial(F.list(k))) {
      return F.NIL;
    }
    // over a symbolic lower bound linear factors too: their Pochhammer quotient is the same
    // rational function, Product((k+1)/(k+4), {k,m,n}) == (1+m)*(2+m)*(3+m)/((2+n)*(3+n)*(4+n))
    final int minDegree = from.isInteger() ? 2 : 1;
    java.util.List<IExpr> upperFactors = nonlinearFactors(numerator, k, minDegree, engine);
    java.util.List<IExpr> lowerFactors = nonlinearFactors(denominator, k, minDegree, engine);
    if (upperFactors.isEmpty() || lowerFactors.isEmpty()) {
      return F.NIL;
    }
    IExpr count = engine.evaluate(F.Plus(F.Subtract(to, from), F.C1));
    IASTAppendable closedForm = F.TimesAlloc(8);
    IExpr rest = together;
    boolean[] used = new boolean[lowerFactors.size()];
    for (IExpr p : upperFactors) {
      for (int i = 0; i < lowerFactors.size(); i++) {
        if (used[i]) {
          continue;
        }
        IExpr q = lowerFactors.get(i);
        int j = shiftBetween(p, q, k, engine);
        if (j != 0) {
          used[i] = true;
          IExpr c = engine.evaluate(F.Divide(leadingCoefficient(p, k, engine),
              leadingCoefficient(q, k, engine)));
          closedForm.append(F.Power(c, count));
          // p/q == c*q(k+j)/q(k), and for j < 0 == c*p(k)/p(k-j)
          closedForm.append(j > 0 ? shiftQuotient(q, j, k, from, to)
              : F.Power(shiftQuotient(p, -j, k, from, to), F.CN1));
          rest = F.Times(rest, q, F.Power(p, F.CN1));
          break;
        }
      }
    }
    if (closedForm.argSize() == 0) {
      return F.NIL;
    }
    rest = engine.evaluate(F.Together(rest));
    IExpr restProduct = rest.isFree(k) ? F.Power(rest, count)
        : engine.evalQuiet(F.Product(rest, F.List(k, from, to)));
    if (!restProduct.isFree(S.Product, true)) {
      return F.NIL;
    }
    closedForm.append(restProduct);
    return engine.evaluate(closedForm);
  }

  /**
   * The irreducible factors of degree <code>minDegree</code> or more of <code>poly</code>, each as
   * often as it occurs.
   */
  private static java.util.List<IExpr> nonlinearFactors(IExpr poly, ISymbol k, int minDegree,
      EvalEngine engine) {
    java.util.List<IExpr> result = new java.util.ArrayList<IExpr>();
    IExpr factorList = engine.evaluate(F.FactorList(poly));
    if (!factorList.isList()) {
      return result;
    }
    for (IExpr pair : (IAST) factorList) {
      if (!pair.isList2() || pair.first().isFree(k)) {
        continue;
      }
      int degree = engine.evaluate(F.Exponent(pair.first(), k)).toIntDefault();
      int multiplicity = pair.second().toIntDefault();
      if (degree >= minDegree && multiplicity > 0 && multiplicity <= MAX_TELESCOPING_SHIFT) {
        for (int i = 0; i < multiplicity; i++) {
          result.add(pair.first());
        }
      }
    }
    return result;
  }

  private static IExpr leadingCoefficient(IExpr poly, ISymbol k, EvalEngine engine) {
    return engine.evaluate(F.Coefficient(poly, k, F.Exponent(poly, k)));
  }

  /**
   * The integer <code>j</code> with <code>p(k) == c*q(k+j)</code> for a constant <code>c</code>,
   * read off the two highest coefficients and checked.
   *
   * @return <code>0</code> if there is no such <code>j</code> up to
   *         {@link #MAX_TELESCOPING_SHIFT}
   */
  private static int shiftBetween(IExpr p, IExpr q, ISymbol k, EvalEngine engine) {
    IExpr degree = engine.evaluate(F.Exponent(p, k));
    if (!degree.isInteger() || !degree.equals(engine.evaluate(F.Exponent(q, k)))) {
      return 0;
    }
    int d = degree.toIntDefault();
    if (d < 1) {
      return 0;
    }
    IExpr leadP = leadingCoefficient(p, k, engine);
    IExpr leadQ = leadingCoefficient(q, k, engine);
    IExpr previous = F.ZZ(d - 1);
    IExpr shift = engine.evaluate(F.Together(F.Divide(
        F.Subtract(F.Divide(F.Coefficient(p, k, previous), leadP),
            F.Divide(F.Coefficient(q, k, previous), leadQ)),
        degree)));
    int j = shift.isInteger() ? shift.toIntDefault() : 0;
    if (j == 0 || j == Integer.MIN_VALUE || Math.abs(j) > MAX_TELESCOPING_SHIFT) {
      return 0;
    }
    IExpr check = engine.evaluate(F.Together(F.Expand(F.Subtract(p,
        F.Times(F.Divide(leadP, leadQ), F.subst(q, k, F.Plus(k, F.ZZ(j))))))));
    return check.isZero() ? j : 0;
  }

  /** <code>Product(q(k+j)/q(k), {k, from, to})</code> for an integer <code>j &gt; 0</code>. */
  private static IExpr shiftQuotient(IExpr q, int j, ISymbol k, IExpr from, IExpr to) {
    IASTAppendable result = F.TimesAlloc(2 * j);
    for (int i = 1; i <= j; i++) {
      result.append(F.Expand(F.subst(q, k, F.Plus(to, F.ZZ(i)))));
    }
    for (int i = 0; i < j; i++) {
      result.append(F.Power(F.Expand(F.subst(q, k, F.Plus(from, F.ZZ(i)))), F.CN1));
    }
    return result;
  }

  /**
   * <code>Product((k+a)^(c*(k+a)+d), {k, lower, upper})</code> for a positive integer
   * <code>lower+a</code>, where every base is a positive integer:
   * <code>(Hyperfactorial(upper+a)/Hyperfactorial(lower+a-1))^c</code> times the product of
   * <code>(k+a)^d</code>.
   *
   * @return {@link F#NIL} if the power isn't of this form
   */
  private static @AllowNIL IExpr hyperfactorialProduct(IExpr base, IExpr exponent, IExpr k, IExpr lower,
      IExpr upper, boolean pochhammerForm, EvalEngine engine) {
    IExpr a = engine.evaluate(F.Expand(F.Subtract(base, k)));
    if (!a.isFree(k)) {
      return F.NIL;
    }
    IExpr start = engine.evaluate(F.Plus(lower, a));
    if (!start.isInteger() || !start.isPositive()) {
      return F.NIL;
    }
    IExpr c = engine.evaluate(F.Together(F.Coefficient(F.Expand(exponent), k)));
    IExpr d = engine.evaluate(F.Expand(F.Subtract(exponent, F.Times(c, base))));
    if (c.isZero() || !c.isFree(k) || !d.isFree(k)) {
      return F.NIL;
    }
    IExpr hyperfactorials = F.Power(F.Divide(F.Hyperfactorial(F.Plus(upper, a)),
        F.Hyperfactorial(F.Subtract(start, F.C1))), c);
    if (d.isZero()) {
      return engine.evaluate(hyperfactorials);
    }
    IExpr rest =
        tryClosedFormReduction(F.Power(base, d), k, lower, upper, pochhammerForm, engine);
    return rest.isPresent() ? engine.evaluate(F.Times(hyperfactorials, rest)) : F.NIL;
  }

  /**
   * The product of a <code>Gamma</code>, factorial, <code>Pochhammer</code> or
   * <code>Binomial</code> of the index, through
   * <code>Product(Gamma(k+a), {k, lower, upper}) == BarnesG(upper+a+1)/BarnesG(lower+a)</code>,
   * and the doubling products <code>Product(1+m(k), ...)</code> with <code>m(k+1) == m(k)^2</code>
   * and <code>Product(Cos(y(k)), ...)</code> with <code>y(k+1) == 2*y(k)</code> or
   * <code>y(k) == 2*y(k+1)</code>, which telescope by <code>1+m == (1-m^2)/(1-m)</code> and
   * <code>Cos(y) == Sin(2*y)/(2*Sin(y))</code>.
   *
   * @return {@link F#NIL} if <code>pK</code> isn't of these forms
   */
  private static @AllowNIL IExpr specialFactorProduct(IExpr pK, IExpr k, IExpr lower, IExpr upper,
      boolean pochhammerForm, EvalEngine engine) {
    if (pK.isFree(k) || !k.isSymbol()) {
      return F.NIL;
    }
    if (pK.isAST(S.Factorial, 2)) {
      return tryClosedFormReduction(F.Gamma(engine.evaluate(F.Plus(pK.first(), F.C1))), k,
          lower, upper, pochhammerForm, engine);
    }
    if (pK.isAST(S.Pochhammer, 3) && pK.first().isFree(k)) {
      IExpr gammaForm = engine.evaluate(
          F.Divide(F.Gamma(F.Plus(pK.first(), pK.second())), F.Gamma(pK.first())));
      return gammaForm.isAST(S.Pochhammer) ? F.NIL
          : tryClosedFormReduction(gammaForm, k, lower, upper, pochhammerForm, engine);
    }
    if (pK.isAST(S.Binomial, 3)) {
      IExpr x = pK.first();
      IExpr y = pK.second();
      IExpr gammaForm = engine.evaluate(F.Divide(F.Gamma(F.Plus(x, F.C1)),
          F.Times(F.Gamma(F.Plus(y, F.C1)), F.Gamma(F.Plus(F.Subtract(x, y), F.C1)))));
      return gammaForm.isAST(S.Binomial) ? F.NIL
          : tryClosedFormReduction(gammaForm, k, lower, upper, pochhammerForm, engine);
    }
    if (pK.isAST(S.Gamma, 2)) {
      IExpr x = pK.first();
      IExpr slope = engine.evaluate(F.Coefficient(x, k));
      IExpr a = engine.evaluate(F.Expand(F.Subtract(x, F.Times(slope, k))));
      if (!a.isFree(k)) {
        return F.NIL;
      }
      if (slope.isOne()) {
        // Gamma(lower+a)*...*Gamma(upper+a)
        IExpr first = engine.evaluate(F.Plus(lower, a));
        if (first.isInteger() && !first.isPositive()) {
          return F.NIL;
        }
        return engine.evaluate(F.Divide(F.BarnesG(F.Plus(upper, a, F.C1)), F.BarnesG(first)));
      }
      if (slope.isMinusOne()) {
        // Gamma(a-upper)*...*Gamma(a-lower)
        IExpr first = engine.evaluate(F.Subtract(a, upper));
        IExpr last = engine.evaluate(F.Subtract(a, lower));
        if ((first.isInteger() && !first.isPositive())
            || (last.isInteger() && !last.isPositive())) {
          return F.NIL;
        }
        return engine.evaluate(F.Divide(F.BarnesG(F.Plus(last, F.C1)), F.BarnesG(first)));
      }
      final int s = slope.toIntDefault();
      if (s >= 2 && s <= MAX_GAMMA_SLOPE) {
        // Gauss: Gamma(s*z) == (2*Pi)^((1-s)/2)*s^(s*z-1/2)*Gamma(z)*Gamma(z+1/s)*...
        IExpr first = engine.evaluate(F.Plus(F.Times(slope, lower), a));
        if (first.isInteger() && !first.isPositive()) {
          return F.NIL;
        }
        IASTAppendable factors = F.TimesAlloc(s + 2);
        factors.append(F.Power(F.C2Pi, F.QQ(1 - s, 2)));
        factors.append(F.Power(slope, F.Plus(x, F.CN1D2)));
        for (int i = 0; i < s; i++) {
          factors.append(F.Gamma(F.Plus(k, F.Divide(F.Plus(a, F.ZZ(i)), slope))));
        }
        IASTAppendable products = F.TimesAlloc(s + 2);
        for (IExpr factor : factors) {
          IExpr product = tryClosedFormReduction(engine.evaluate(factor), k, lower, upper,
              pochhammerForm, engine);
          if (product.isNIL()) {
            return F.NIL;
          }
          products.append(product);
        }
        return engine.evaluate(products);
      }
      return F.NIL;
    }
    final ISymbol var = (ISymbol) k;
    IExpr count = F.Plus(F.Subtract(upper, lower), F.C1);
    if (pK.isPlus()) {
      IExpr unity = rootOfUnityFactors((IAST) pK, var, lower, engine.evaluate(count), engine);
      if (unity.isPresent()) {
        return unity;
      }
      IExpr square = squaredHalfAngle((IAST) pK, var, engine);
      if (square.isPresent()) {
        IExpr halves = tryClosedFormReduction(square, k, lower, upper, pochhammerForm, engine);
        return halves.isPresent()
            ? engine.evaluate(F.Times(F.Power(F.C2, count), F.Sqr(halves)))
            : F.NIL;
      }
      IExpr m = geometricTowerTerm((IAST) pK, var, engine);
      if (m.isPresent()) {
        IExpr denominator = engine.evaluate(F.Subtract(F.C1, F.subst(m, k, lower)));
        if (denominator.isZero()) {
          // m(lower) == 1 and the quotients (1-m^p)/(1-m) are 0/0
          return F.NIL;
        }
        return engine.evaluate(
            F.Divide(F.Subtract(F.C1, F.subst(m, k, F.Plus(upper, F.C1))), denominator));
      }
      return F.NIL;
    }
    if (pK.isAST1() && pK.isFunctionID(ID.Sin, ID.Cos, ID.Tan, ID.Cot)) {
      IExpr sines = lower.isOne() ? rootOfUnitySines(pK, var, upper, engine) : F.NIL;
      if (sines.isNIL()) {
        sines = shiftedRootOfUnitySines(pK, var, lower, engine.evaluate(count), engine);
      }
      if (sines.isPresent()) {
        return sines;
      }
    }
    if (pK.isAST1() && pK.isFunctionID(ID.Sec, ID.Sech, ID.Csc)) {
      IExpr reciprocal = specialFactorProduct(
          F.unaryAST1(pK.isAST(S.Sec) ? S.Cos : pK.isAST(S.Csc) ? S.Sin : S.Cosh, pK.first()), k,
          lower, upper, pochhammerForm, engine);
      return reciprocal.isPresent() ? engine.evaluate(F.Power(reciprocal, F.CN1)) : F.NIL;
    }
    if (pK.isAST1() && pK.isFunctionID(ID.Cos, ID.Cosh) && hasExponentialIn(pK.first(), var)) {
      final IBuiltInSymbol sin = pK.isAST(S.Cos) ? S.Sin : S.Sinh;
      IExpr y = pK.first();
      IExpr next = F.subst(y, k, F.Plus(k, F.C1));
      if (holdsAtSamples(next, F.Times(F.C2, y), var, engine)) {
        IExpr sinLower = engine.evaluate(F.unaryAST1(sin, F.subst(y, k, lower)));
        if (sinLower.isZero()) {
          // Cos(y) == Sin(2*y)/(2*Sin(y)) is 0/0 for the first factor
          return F.NIL;
        }
        return engine.evaluate(F.Divide(F.unaryAST1(sin, F.subst(y, k, F.Plus(upper, F.C1))),
            F.Times(F.Power(F.C2, count), sinLower)));
      }
      if (holdsAtSamples(F.Times(F.C2, next), y, var, engine)) {
        return engine.evaluate(F.Divide(F.unaryAST1(sin, F.subst(y, k, F.Subtract(lower, F.C1))),
            F.Times(F.Power(F.C2, count), F.unaryAST1(sin, F.subst(y, k, upper)))));
      }
    }
    return F.NIL;
  }

  /**
   * The product of <code>Sin</code>, <code>Cos</code>, <code>Tan</code> or <code>Cot</code> of
   * <code>Pi*k/m</code> for
   * <code>k = 1, ..., upper</code>, a value of the polynomial with the roots of unity as its zeros:
   *
   * <pre>
   * Sin: m/2^(m-1)          for m == upper+1
   * Sin: Sqrt(m)/2^upper    for m == 2*upper+1
   * Cos: 1/2^upper          for m == 2*upper+1
   * Cos: Sin(m*Pi/2)/2^upper  for m == upper+1
   * Sin, Cos: Sqrt(upper+1)/2^upper  for m == 2*(upper+1)
   * </pre>
   *
   * @return {@link F#NIL} if the bound isn't of this form
   */
  private static @AllowNIL IExpr rootOfUnitySines(IExpr function, ISymbol k, IExpr upper,
      EvalEngine engine) {
    final IExpr slope = engine.evaluate(F.Divide(function.first(), k));
    if (!slope.isFree(k) || slope.isZero()) {
      return F.NIL;
    }
    final IExpr m = engine.evaluate(F.Divide(S.Pi, slope));
    final IExpr power = F.Power(F.C2, F.Negate(upper));
    final boolean isQuotient = function.isFunctionID(ID.Tan, ID.Cot);
    if (engine.evaluate(F.Expand(F.Subtract(m, F.Plus(F.Times(F.C2, upper), F.C1)))).isZero()) {
      if (isQuotient) {
        return engine.evaluate(F.Power(m, function.isAST(S.Tan) ? F.C1D2 : F.CN1D2));
      }
      return engine.evaluate(function.isAST(S.Sin) ? F.Times(F.Sqrt(m), power) : power);
    }
    if (engine.evaluate(F.Expand(F.Subtract(m, F.Times(F.C2, F.Plus(upper, F.C1))))).isZero()) {
      return isQuotient ? F.C1
          : engine.evaluate(F.Times(F.Sqrt(F.Plus(upper, F.C1)), power));
    }
    if (!isQuotient
        && engine.evaluate(F.Expand(F.Subtract(m, F.Plus(upper, F.C1)))).isZero()) {
      return engine.evaluate(F.Times(
          function.isAST(S.Sin) ? m : F.Sin(F.Times(F.C1D2, S.Pi, m)), power));
    }
    return F.NIL;
  }

  /**
   * The product of <code>Sin(a+Pi*k/m)</code> or <code>Cos(a+Pi*k/m)</code> over
   * <code>m == count</code> consecutive integers <code>k = lower, lower+1, ...</code>:
   * <code>Sin(b)*Sin(b+Pi/m)*...*Sin(b+(m-1)*Pi/m) == Sin(m*b)/2^(m-1)</code>.
   *
   * @return {@link F#NIL} if the factor isn't of this form
   */
  private static @AllowNIL IExpr shiftedRootOfUnitySines(IExpr function, ISymbol k, IExpr lower,
      IExpr count, EvalEngine engine) {
    if (!function.isFunctionID(ID.Sin, ID.Cos)) {
      return F.NIL;
    }
    final IExpr y = function.first();
    final IExpr slope = engine.evaluate(F.Coefficient(y, k));
    if (!slope.isFree(k) || slope.isZero()
        || !engine.evaluate(F.Together(F.Subtract(F.Times(slope, count), S.Pi))).isZero()) {
      return F.NIL;
    }
    IExpr b = engine.evaluate(F.Expand(F.Subtract(y, F.Times(slope, k))));
    if (!b.isFree(k)) {
      return F.NIL;
    }
    b = F.Plus(b, F.Times(slope, lower));
    if (function.isAST(S.Cos)) {
      b = F.Plus(b, F.CPiHalf);
    }
    return engine.evaluate(F.Times(F.Sin(F.Expand(F.Together(F.Times(count, b)))),
        F.Power(F.C2, F.Subtract(F.C1, count))));
  }

  /**
   * The product of <code>c+d*E^(b+u*k)</code> with <code>c, d, b</code> free of <code>k</code> over
   * <code>n == count</code> consecutive integers <code>k = lower, lower+1, ...</code>, where
   * <code>u</code> is <code>2*Pi*I/n</code> or <code>-2*Pi*I/n</code>: the exponentials are all
   * <code>n</code>-th roots of unity, so the product is
   * <code>c^n-(-d*E^(b+u*lower))^n</code>.
   *
   * @return {@link F#NIL} if the sum isn't of this form
   */
  private static @AllowNIL IExpr rootOfUnityFactors(IAST plus, ISymbol k, IExpr lower,
      IExpr count, EvalEngine engine) {
    final IASTAppendable constant = F.PlusAlloc(plus.argSize());
    IExpr term = F.NIL;
    for (IExpr arg : plus) {
      if (arg.isFree(k)) {
        constant.append(arg);
      } else if (term.isNIL()) {
        term = arg;
      } else {
        return F.NIL;
      }
    }
    if (term.isNIL() || constant.isEmpty()) {
      return F.NIL;
    }
    final IASTAppendable factors = F.TimesAlloc(4);
    IExpr exponent = F.NIL;
    for (IExpr factor : term.isTimes() ? (IAST) term : F.Times(term)) {
      if (factor.isFree(k)) {
        factors.append(factor);
      } else if (exponent.isNIL() && factor.isExp()) {
        exponent = factor.exponent();
      } else {
        return F.NIL;
      }
    }
    if (exponent.isNIL()) {
      return F.NIL;
    }
    final IExpr u = engine.evaluate(F.Coefficient(F.Expand(exponent), k));
    final IExpr b = engine.evaluate(F.Expand(F.Subtract(exponent, F.Times(u, k))));
    if (!u.isFree(k) || !b.isFree(k)) {
      return F.NIL;
    }
    final IExpr turns = engine.evaluate(F.Together(F.Divide(F.Times(u, count), F.C2Pi)));
    if (!turns.equals(F.CI) && !turns.equals(F.CNI)) {
      return F.NIL;
    }
    // the first of the n roots, a root of unity of its own for an integer lower bound
    final IExpr phase = lower.isInteger() ? F.C1 : F.Exp(F.Times(count, u, lower));
    return engine.evaluate(F.Subtract(F.Power(constant.oneIdentity0(), count),
        F.Times(F.Power(F.Times(F.CN1, factors.oneIdentity1()), count),
            F.Exp(F.Expand(F.Times(count, b))), phase)));
  }

  /**
   * <code>Cos(y/2)</code> for <code>1+Cos(y) == 2*Cos(y/2)^2</code> and <code>Cosh(y/2)</code> for
   * <code>1+Cosh(y)</code>, if <code>y</code> contains an exponential in <code>k</code>.
   *
   * @return {@link F#NIL} otherwise
   */
  private static @AllowNIL IExpr squaredHalfAngle(IAST plus, ISymbol k, EvalEngine engine) {
    if (!plus.isAST2() || !plus.arg1().isOne() || !plus.arg2().isAST1()
        || !plus.arg2().isFunctionID(ID.Cos, ID.Cosh)) {
      return F.NIL;
    }
    final IAST cos = (IAST) plus.arg2();
    return hasExponentialIn(cos.arg1(), k)
        ? engine.evaluate(cos.setAtCopy(1, F.Times(F.C1D2, cos.arg1())))
        : F.NIL;
  }

  /**
   * <code>Product(term, {k, from, Infinity})</code> for an integer power of <code>Cos(y)</code>,
   * <code>Cosh(y)</code>, <code>Sec(y)</code>, <code>Sech(y)</code> or <code>(1+Cos(y))/2</code> with
   * <code>y(k) == 2*y(k+1)</code>: <code>Cos(y(from))*Cos(y(from)/2)*... == Sin(2*y(from))/(2*y(from))
   * </code>.
   *
   * @return {@link F#NIL} if the factor isn't of this form
   */
  private static @AllowNIL IExpr infiniteHalvingProduct(IExpr term, ISymbol k, IExpr from,
      EvalEngine engine) {
    if (term.isPower() && term.exponent().isInteger()) {
      final IExpr base = infiniteHalvingProduct(term.base(), k, from, engine);
      return base.isPresent() ? engine.evaluate(F.Power(base, term.exponent())) : F.NIL;
    }
    if (term.isTimes() && term.argSize() == 2 && term.first().equals(F.C1D2)
        && term.second().isPlus()) {
      final IExpr half = squaredHalfAngle((IAST) term.second(), k, engine);
      return half.isPresent() ? infiniteHalvingProduct(F.Sqr(half), k, from, engine) : F.NIL;
    }
    if (!term.isAST1() || !term.isFunctionID(ID.Cos, ID.Cosh, ID.Sec, ID.Sech)
        || !hasExponentialIn(term.first(), k)) {
      return F.NIL;
    }
    final IExpr y = term.first();
    if (!holdsAtSamples(F.Times(F.C2, F.subst(y, k, F.Plus(k, F.C1))), y, k, engine)) {
      return F.NIL;
    }
    final IExpr doubled = engine.evaluate(F.Times(F.C2, F.subst(y, k, from)));
    if (doubled.isPossibleZero(true)) {
      return F.NIL;
    }
    final IExpr value = F.Divide(
        F.unaryAST1(term.isFunctionID(ID.Cos, ID.Sec) ? S.Sin : S.Sinh, doubled), doubled);
    return engine.evaluate(term.isFunctionID(ID.Cos, ID.Cosh) ? value : F.Power(value, F.CN1));
  }

  /**
   * The term <code>m(k)</code> of <code>1+m+m^2+...+m^(p-1)</code>, a sum with <code>p</code>
   * terms, if <code>m(k+1) == m(k)^p</code> and <code>m</code> contains an exponential in
   * <code>k</code>: <code>x^(3^k)</code> for <code>1+x^(3^k)+x^(2*3^k)</code>. Such a sum is
   * <code>(1-m(k+1))/(1-m(k))</code>.
   *
   * @return {@link F#NIL} otherwise
   */
  private static @AllowNIL IExpr geometricTowerTerm(IAST plus, ISymbol k, EvalEngine engine) {
    final int p = plus.argSize();
    if (p == 2) {
      return doublingTerm(plus, k, engine);
    }
    if (p > MAX_GAMMA_SLOPE || !hasExponentialIn(plus, k)) {
      return F.NIL;
    }
    for (IExpr m : plus) {
      if (m.isFree(k) || !hasExponentialIn(m, k)) {
        continue;
      }
      final IASTAppendable powers = F.PlusAlloc(p);
      for (int i = 0; i < p; i++) {
        powers.append(F.Power(m, F.ZZ(i)));
      }
      if (holdsAtSamples(F.subst(m, k, F.Plus(k, F.C1)), F.Power(m, F.ZZ(p)), k, engine)
          && holdsAtSamples(plus, powers, k, engine)) {
        return m;
      }
    }
    return F.NIL;
  }

  /**
   * <code>m = term-1</code> if <code>m(k+1) == m(k)^2</code> and <code>m</code> contains an
   * exponential in <code>k</code>, like <code>x^(2^k)</code>.
   *
   * @return {@link F#NIL} otherwise
   */
  private static @AllowNIL IExpr doublingTerm(IExpr term, ISymbol k, EvalEngine engine) {
    if (!term.isPlus()) {
      return F.NIL;
    }
    IExpr m = engine.evaluate(F.Subtract(term, F.C1));
    if (hasExponentialIn(m, k)
        && holdsAtSamples(F.subst(m, k, F.Plus(k, F.C1)), F.Sqr(m), k, engine)) {
      return m;
    }
    return F.NIL;
  }

  /** Whether <code>expr</code> contains a power with a base free of <code>k</code> and an exponent which isn't. */
  private static boolean hasExponentialIn(IExpr expr, ISymbol k) {
    return expr.has(x -> x.isPower() && x.base().isFree(k) && !x.exponent().isFree(k), true);
  }

  /**
   * <code>Product(1+m(k), {k, from, Infinity})</code> with <code>m(k+1) == m(k)^2</code>, or of
   * a longer sum <code>1+m+m^2+...</code> of {@link #geometricTowerTerm(IAST, ISymbol, EvalEngine)}, where
   * <code>m(k)</code> tends to <code>0</code>: <code>1/(1-m(from))</code>. For a number
   * <code>m(from)</code> inside the unit circle only; with symbols this circle is assumed.
   *
   * @return {@link F#NIL} if the factor isn't of this form
   */
  private static @AllowNIL IExpr infiniteDoublingProduct(IExpr term, ISymbol k, IExpr from,
      EvalEngine engine) {
    IExpr m = term.isPlus() ? geometricTowerTerm((IAST) term, k, engine) : F.NIL;
    if (m.isNIL()) {
      return F.NIL;
    }
    IExpr first = engine.evaluate(F.subst(m, k, from));
    if (first.isNumericFunction(true)
        && !engine.evalQuiet(F.Less(F.Abs(first), F.C1)).isTrue()) {
      return F.NIL;
    }
    return engine.evaluate(F.Divide(F.C1, F.Subtract(F.C1, first)));
  }

  /** Complex values of the parameters in {@link #holdsAtSamples}. */
  private static final IExpr[] COMPLEX_PARAMETER_VALUES = {F.CC(F.QQ(1, 3), F.QQ(1, 5)),
      F.CC(F.QQ(-2, 7), F.QQ(3, 11)), F.CC(F.QQ(3, 13), F.QQ(-4, 17)),
      F.CC(F.QQ(-5, 19), F.QQ(-2, 23))};

  /**
   * Whether <code>lhs == rhs</code> for the integers <code>k = 1, 2, 3</code> and complex values of
   * the other variables, to 25 digits.
   */
  private static boolean holdsAtSamples(IExpr lhs, IExpr rhs, ISymbol k, EvalEngine engine) {
    IAST variables = new VariablesSet(F.List(lhs, rhs)).getVarList();
    IASTAppendable rules = F.ListAlloc(variables.argSize() + 1);
    int p = 0;
    for (IExpr v : variables) {
      if (v.equals(k)) {
        continue;
      }
      if (p >= COMPLEX_PARAMETER_VALUES.length) {
        return false;
      }
      rules.append(F.Rule(v, COMPLEX_PARAMETER_VALUES[p++]));
    }
    final long millis =
        org.matheclipse.core.basic.MachineProfile.millis(PARTIAL_PRODUCT_MILLIS);
    for (int i = 1; i <= 3; i++) {
      IASTAppendable point = rules.copyAppendable();
      point.append(F.Rule(k, F.ZZ(i)));
      IExpr left = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.N(F.ReplaceAll(lhs, point), F.ZZ(30))), millis);
      IExpr right = TimeLimits.callOrNil(engine,
          () -> engine.evalQuiet(F.N(F.ReplaceAll(rhs, point), F.ZZ(30))), millis);
      if (left.isNIL() || right.isNIL() || !left.isNumber() || !right.isNumber()) {
        return false;
      }
      double scale = engine.evalQuiet(F.Abs(left)).evalfNaN();
      double difference = engine.evalQuiet(F.Abs(F.Subtract(left, right))).evalfNaN();
      if (Double.isNaN(scale) || Double.isNaN(difference)
          || difference > 1.0e-25 * Math.max(1.0, scale)) {
        return false;
      }
    }
    return true;
  }

  /**
   * The value of <code>Product(num/den, {k, from, Infinity})</code> which doesn't converge to a
   * nonzero number: the factors behave like <code>L*k^e*(1+s/k)</code>, <code>L</code> the quotient
   * of the leading coefficients, <code>e</code> the difference of the degrees and <code>s</code>
   * the difference of the sums of the roots of the denominator and the numerator. The partial
   * products tend to <code>0</code> if <code>e &lt; 0</code>, <code>|L| &lt; 1</code> or
   * <code>|L| == 1, s &lt; 0</code>; they grow beyond every bound if <code>e &gt; 0</code>,
   * <code>|L| &gt; 1</code> or <code>|L| == 1, s &gt; 0</code>. Parameters may occur if
   * <code>L</code> and <code>s</code> are numbers: <code>Product((k+a)/(k+a+1), {k, 1, Infinity})
   * </code> is <code>0</code>.
   *
   * @return <code>0</code>, {@link F#CInfinity} if the product diverges, or {@link F#NIL} if
   *         <code>L</code> or <code>s</code> isn't a real number, or a factor of the denominator
   *         vanishes
   */
  private static @AllowNIL IExpr divergentProduct(IExpr numerator, IExpr denominator, ISymbol k,
      IExpr from, EvalEngine engine) {
    if (!from.isInteger() || hasIntegerRootFrom(denominator, k, (IInteger) from, engine)) {
      return F.NIL;
    }
    if (hasIntegerRootFrom(numerator, k, (IInteger) from, engine)) {
      return F.C0;
    }
    int dN = engine.evaluate(F.Exponent(numerator, k)).toIntDefault();
    int dD = engine.evaluate(F.Exponent(denominator, k)).toIntDefault();
    // toIntDefault() returns Integer.MIN_VALUE, a negative number, for a non-integer exponent
    if (dN < 0 || dD < 0) {
      return F.NIL;
    }
    IExpr leadN = engine.evaluate(F.Coefficient(numerator, k, F.ZZ(dN)));
    IExpr leadD = engine.evaluate(F.Coefficient(denominator, k, F.ZZ(dD)));
    IExpr quotient = engine.evaluate(F.Together(F.Divide(leadN, leadD)));
    if (!quotient.isNumericFunction(true)) {
      return F.NIL;
    }
    int e = dN - dD;
    if (e < 0) {
      return F.C0;
    }
    if (e > 0) {
      return F.CInfinity;
    }
    IExpr absQuotient = engine.evaluate(F.Abs(quotient));
    if (engine.evaluate(F.Less(absQuotient, F.C1)).isTrue()) {
      return F.C0;
    }
    if (engine.evaluate(F.Greater(absQuotient, F.C1)).isTrue()) {
      return F.CInfinity;
    }
    if (dN < 1) {
      return F.NIL;
    }
    IExpr s = engine.evaluate(F.Together(F.Subtract(
        F.Divide(F.Coefficient(numerator, k, F.ZZ(dN - 1)), leadN),
        F.Divide(F.Coefficient(denominator, k, F.ZZ(dD - 1)), leadD))));
    if (s.isZero()) {
      // a product of factors -1+O(1/k^2), which oscillates
      return F.NIL;
    }
    // the absolute value of the partial products grows like n^Re(s)
    final IExpr re = engine.evaluate(F.Re(s));
    if (isTrueUnderAssumptions(F.Less(re, F.C0), engine)) {
      return F.C0;
    }
    if (isTrueUnderAssumptions(F.Greater(re, F.C0), engine)) {
      return F.CInfinity;
    }
    if (re.isZero() && s.isNumericFunction(true)) {
      // the absolute value has a limit, the argument grows like Im(s)*Log(n)
      return F.CComplexInfinity;
    }
    // a parameter in s
    return F.NIL;
  }

  /** Whether <code>f</code> has a power whose base and exponent both contain <code>k</code>. */
  private static boolean hasVariablePower(IExpr f, ISymbol k) {
    return !f.isFree(x -> x.isPower() && !x.base().isFree(k) && !x.exponent().isFree(k), true);
  }

  /**
   * The number of factors after the last change of sign of their bases, which are tested to be
   * positive before the asymptotic behaviour.
   */
  private static final int POSITIVE_FACTORS = 10;

  /** The most factors which are tested to be positive one by one. */
  private static final int MAX_TESTED_FACTORS = 1000;

  /**
   * The number of indices from <code>from</code> on, after which the bases of an infinite product
   * keep their signs: behind all real zeros and poles of the ones which are rational functions of
   * <code>k</code>. Another base has to be known as positive.
   *
   * @param bases the factors, and the bases of the factors which are powers
   * @return <code>-1</code> if it isn't known, or too large
   */
  private static int indicesBeforeLastSign(IAST bases, ISymbol k, IInteger from,
      EvalEngine engine) {
    double last = 0.0;
    for (IExpr base : bases) {
      if (base.isFree(k, true)) {
        continue;
      }
      final IExpr fraction = engine.evalQuiet(F.Together(base));
      for (IExpr part : new IExpr[] {engine.evalQuiet(F.Numerator(fraction)),
          engine.evalQuiet(F.Denominator(fraction))}) {
        final IExpr factors =
            part.isPolynomial(F.list(k)) ? engine.evalQuiet(F.FactorSquareFreeList(part)) : F.NIL;
        if (!factors.isList()) {
          if (!isGreaterFrom(base, F.C0, k, from, engine)) {
            return -1;
          }
          break;
        }
        for (IExpr factor : (IAST) factors) {
          if (factor.first().isFree(k, true)) {
            continue;
          }
          final double[] roots = RootsFunctions.isolatedRealRoots(factor.first(), k, engine);
          if (roots == null) {
            return -1;
          }
          if (roots.length > 0) {
            last = Math.max(last, roots[roots.length - 1] - from.doubleValue());
          }
        }
      }
    }
    // one more for the rounding of the root
    return last < MAX_TESTED_FACTORS ? (int) Math.ceil(last) + 1 : -1;
  }

  /**
   * The value of <code>Product(f, {k, from, Infinity})</code> which doesn't converge to a nonzero
   * number, for a factor with a power whose base and exponent contain <code>k</code>, as
   * <code>(1+1/k)^k</code>. The logarithm of a positive factor decides: if it tends to a number
   * <code>L != 0</code> or to an infinity, or if <code>k*Log(f)</code> does so, the partial products
   * tend to <code>0</code> for a negative value, and grow beyond every bound for a positive one.
   *
   * @return <code>0</code>, also if a factor is <code>0</code>, {@link F#CInfinity} if the product
   *         diverges, or {@link F#NIL} if the product may converge, or a factor isn't known to be
   *         positive
   */
  private static @AllowNIL IExpr divergentPowerProduct(IExpr f, ISymbol k, IInteger from,
      EvalEngine engine) {
    if (!hasVariablePower(f, k)) {
      return F.NIL;
    }
    for (int i = 0; i < POSITIVE_FACTORS; i++) {
      final IExpr factor = engine.evalQuiet(F.subst(f, k, from.add(i)));
      if (!factor.isPositiveResult()) {
        return F.NIL;
      }
    }
    final IASTAppendable logs = F.PlusAlloc(4);
    final IASTAppendable bases = F.ListAlloc(4);
    for (IExpr factor : f.isTimes() ? (IAST) f : F.Times(f)) {
      bases.append(factor.isPower() ? factor.base() : factor);
      logs.append(factor.isPower() ? F.Times(factor.exponent(), F.Log(factor.base()))
          : F.Log(factor));
    }
    final int changing = indicesBeforeLastSign(bases, k, from, engine);
    if (changing < 0) {
      return F.NIL;
    }
    boolean isPositive = true;
    for (int i = POSITIVE_FACTORS; i < changing + POSITIVE_FACTORS; i++) {
      engine.checkTimeLimit();
      final IInteger index = from.add(i);
      if (bases.exists(base -> engine.evalQuiet(F.subst(base, k, index)).isZero())) {
        // each partial product from this index on is 0, unless there is a pole
        return isFiniteFrom(f, k, from, engine) ? F.C0 : F.NIL;
      }
      // a power of a positive base is positive, without the calculation of a large number
      isPositive = isPositive
          && (bases.forAll(base -> engine.evalQuiet(F.subst(base, k, index)).isPositiveResult())
              || engine.evalQuiet(F.subst(f, k, index)).isPositiveResult());
    }
    if (!isPositive) {
      return F.NIL;
    }
    final IExpr log = engine.evalQuiet(logs.oneIdentity0());
    for (IExpr g : new IExpr[] {log, F.Times(k, log)}) {
      final IExpr limit = engine.evalQuiet(F.TimeConstrained(
          F.Limit(g, F.Rule(k, F.CInfinity)), F.ZZ(LIMIT_SECONDS)));
      if (limit.isNegativeInfinity() || limit.isNegativeResult()) {
        return F.C0;
      }
      if (limit.isInfinity() || limit.isPositiveResult()) {
        return F.CInfinity;
      }
      if (!limit.isZero()) {
        return F.NIL;
      }
    }
    return F.NIL;
  }

  /** Whether <code>$Assumptions</code> says something about the parameters. */
  private static boolean hasAssumptions() {
    final IExpr assumptions = S.$Assumptions.assignedValue();
    return assumptions != null && !assumptions.isTrue();
  }

  /** Whether <code>relation</code> is <code>True</code>, with parameters under the assumptions. */
  private static boolean isTrueUnderAssumptions(IExpr relation, EvalEngine engine) {
    return engine.evalQuiet(relation).isTrue()
        || (hasAssumptions() && engine.evalQuiet(F.Refine(relation)).isTrue());
  }

  /** Whether <code>expr</code> is <code>0</code>, with parameters under the assumptions. */
  private static boolean isZeroUnderAssumptions(IExpr expr, EvalEngine engine) {
    return expr.isZero() || (hasAssumptions() && !expr.isNumericFunction(true)
        && engine.evalQuiet(F.Refine(F.Equal(expr, F.C0))).isTrue());
  }

  /** The most primes before the first one of {@link #primePowerProduct}. */
  private static final int MAX_FIRST_PRIMES = 20;

  /**
   * <code>Product((1 - c*Prime(k)^(-s))^e, {k, from, Infinity})</code> for <code>c = 1</code> or
   * <code>c = -1</code>, an integer <code>e</code> and an <code>s</code> which is no rational
   * number: <code>Zeta(s)^(-e)</code> or <code>(Zeta(s)/Zeta(2*s))^e</code>. For a number
   * <code>s</code> the product converges for <code>Re(s) &gt; 1</code>, and for
   * <code>Re(s) == 1</code> if <code>s != 1</code>; a symbol is assumed to be of this kind if the
   * assumptions don't contradict it.
   *
   * @return {@link F#NIL} if the factor isn't of this form
   */
  private static @AllowNIL IExpr primePowerProduct(IExpr factor, ISymbol k, IInteger from,
      EvalEngine engine) {
    IExpr base = factor;
    int e = 1;
    if (factor.isPower()) {
      base = factor.base();
      e = factor.exponent().toIntDefault();
    }
    final int first = from.toIntDefault();
    if (F.isNotPresent(e) || e == 0 || !base.isPlus() || first < 1
        || first > MAX_FIRST_PRIMES) {
      return F.NIL;
    }
    IExpr power = engine.evaluate(F.Subtract(base, F.C1));
    boolean isPlus = true;
    if (!power.isPower()) {
      power = engine.evaluate(F.Negate(power));
      isPlus = false;
    }
    if (!power.isPower() || !power.base().isAST(S.Prime, 2) || !power.base().first().equals(k)
        || !power.exponent().isFree(k)) {
      return F.NIL;
    }
    final IExpr s = engine.evaluate(F.Negate(power.exponent()));
    if (s.isNumericFunction(true)) {
      final IExpr re = engine.evaluate(F.Re(s));
      if (!engine.evalQuiet(F.Greater(re, F.C1)).isTrue()
          && !(engine.evalQuiet(F.Equal(re, F.C1)).isTrue()
              && engine.evalQuiet(F.Unequal(s, F.C1)).isTrue())) {
        return F.NIL;
      }
    } else if (hasAssumptions()
        && engine.evalQuiet(F.Refine(F.Greater(F.Re(s), F.C1))).isFalse()) {
      return F.NIL;
    }
    final IASTAppendable result = F.TimesAlloc(first + 1);
    final IExpr zeta = isPlus ? F.Divide(F.Zeta(s), F.Zeta(F.Times(F.C2, s)))
        : F.Power(F.Zeta(s), F.CN1);
    result.append(F.Power(zeta, F.ZZ(e)));
    for (int i = 1; i < first; i++) {
      final IExpr value = engine.evaluate(F.subst(factor, k, F.ZZ(i)));
      if (value.isZero()) {
        return F.NIL;
      }
      result.append(F.Power(value, F.CN1));
    }
    return engine.evaluate(result);
  }

  /** An inexact factor below this number isn't used as a divisor. */
  private static final double CANCELLED_FACTOR = 1.0E-6;

  /**
   * <code>Product(1 - c/BesselJZero(n, k)^2, {k, from, Infinity})</code>, the product of
   * <code>Gamma(n+1)*(2/x)^n*BesselJ(n, x)</code> with <code>x^2 == c</code> over the zeros of the
   * Bessel function. It holds for <code>n &gt; -1</code>, where all zeros are real; for a negative
   * integer the zeros are those of the order <code>-n</code>.
   *
   * @return {@link F#NIL} if the factor isn't of this form
   */
  private static @AllowNIL IExpr besselZeroProduct(IExpr factor, ISymbol k, IInteger from,
      EvalEngine engine) {
    final int first = from.toIntDefault();
    if (!factor.isPlus() || factor.isFreeAST(S.BesselJZero) || first < 1
        || first > MAX_FIRST_PRIMES) {
      return F.NIL;
    }
    final IExpr[] order = new IExpr[1];
    factor.isFree(x -> {
      if (x.isAST(S.BesselJZero, 3) && x.second().equals(k) && x.first().isFree(k)) {
        order[0] = x.first();
      }
      return false;
    }, false);
    IExpr n = order[0];
    if (n == null) {
      return F.NIL;
    }
    final IExpr c = engine.evaluate(F.Times(F.Subtract(F.C1, factor),
        F.Sqr(F.binaryAST2(S.BesselJZero, n, k))));
    if (!c.isFree(k) || c.isZero()) {
      return F.NIL;
    }
    if (n.isInteger()) {
      n = ((IInteger) n).abs();
    } else if (n.isNumericFunction(true) ? !engine.evalTrue(F.Greater(n, F.CN1))
        : hasAssumptions()
            && engine.evalQuiet(F.Refine(F.Greater(n, F.CN1))).isFalse()) {
      return F.NIL;
    }
    // the product is an even function of x: for an integer order each square root will do
    final IExpr root = F.Sqrt(c);
    final IExpr x = engine.evaluate(n.isInteger() ? F.PowerExpand(root) : root);
    final IASTAppendable result = F.TimesAlloc(first + 2);
    result.append(F.Gamma(F.Plus(n, F.C1)));
    IExpr zero = F.NIL;
    for (int i = 1; i < first; i++) {
      final IExpr value = engine.evaluate(F.subst(factor, k, F.ZZ(i)));
      if (value.isInexactNumber()
          && engine.evalTrue(F.Less(F.Abs(value), F.num(CANCELLED_FACTOR)))) {
        // the digits of the factor are cancelled
        return F.NIL;
      }
      if (value.isZero() || engine.evalQuiet(F.PossibleZeroQ(value)).isTrue()) {
        zero = F.binaryAST2(S.BesselJZero, order[0], F.ZZ(i));
        continue;
      }
      result.append(F.Power(value, F.CN1));
    }
    if (zero.isPresent()) {
      // BesselJ(n,x)/(1-x^2/z^2) tends to z/2*BesselJ(n+1,z) at the zero z
      result.append(F.Power(F.Divide(F.C2, zero), n));
      result.append(F.Times(F.C1D2, zero, F.BesselJ(F.Plus(n, F.C1), zero)));
    } else {
      result.append(F.Power(F.Divide(F.C2, x), n));
      result.append(F.BesselJ(n, x));
    }
    return engine.evaluate(result);
  }

  /**
   * The infinite product of a rational function of <code>k</code> and <code>(-1)^k</code> whose
   * factors tend to <code>1</code>, as the product of the pairs <code>f(k)*f(k+1)</code>, which
   * are rational functions.
   *
   * @return {@link F#NIL} if the factor isn't of this form or the product of the pairs has no
   *         closed form
   */
  private static @AllowNIL IExpr alternatingRationalProduct(IExpr factor, ISymbol k, IInteger from,
      EvalEngine engine) {
    if (factor.isFree(x -> x.isPower() && x.base().isMinusOne() && !x.exponent().isFree(k),
        true)) {
      return F.NIL;
    }
    final IExpr[] values = new IExpr[2];
    final ISymbol j = F.Dummy("j");
    for (int i = 0; i < 2; i++) {
      final int index = i;
      final boolean isEven = from.isEven() == (i == 0);
      final IExpr withSign = F.subst(factor, x -> {
        if (x.isPower() && x.base().isMinusOne() && !x.exponent().isFree(k)) {
          final IExpr offset = engine.evaluate(F.Subtract(x.exponent(), k));
          if (offset.isInteger()) {
            return isEven == ((IInteger) offset).isEven() ? F.C1 : F.CN1;
          }
        }
        return F.NIL;
      });
      final IExpr rational = engine.evaluate(F.Together(withSign));
      if (!engine.evaluate(F.Numerator(rational)).isPolynomial(F.list(k))
          || !engine.evaluate(F.Denominator(rational)).isPolynomial(F.list(k))
          || !engine.evalQuiet(F.Limit(rational, F.Rule(k, F.CInfinity))).isOne()) {
        return F.NIL;
      }
      values[index] =
          F.subst(rational, k, F.Plus(from.add(F.ZZ(index)), F.Times(F.C2, j)));
    }
    final IExpr pair = engine.evaluate(F.Together(F.Times(values[0], values[1])));
    if (pair.isOne()) {
      return F.C1;
    }
    final IExpr result = infiniteRationalProduct(pair, j, F.C0, engine);
    return result.isPresent() && result.isDirectedInfinity()
        ? Errors.printMessage(S.Product, "div", F.List(), engine)
        : result;
  }

  /**
   * <code>Product(b1^e1*b2^e2*..., {k, from, Infinity})</code> with exponents which contain
   * <code>k</code>, as <code>Exp(Sum(e1*Log(b1) + e2*Log(b2) + ..., {k, from, Infinity}))</code> if
   * this sum has a closed form.
   */
  private static @AllowNIL IExpr exponentialOfLogSum(IExpr f, ISymbol k, IExpr from,
      EvalEngine engine) {
    final IAST factors = f.isTimes() ? (IAST) f : F.Times(f);
    if (!factors.exists(x -> x.isPower() && !x.exponent().isFree(k))) {
      return F.NIL;
    }
    final IASTAppendable logs = F.PlusAlloc(factors.argSize());
    for (IExpr factor : factors) {
      logs.append(factor.isPower() ? F.Times(factor.exponent(), F.Log(factor.base()))
          : F.Log(factor));
    }
    final IExpr sum = TimeLimits.callOrNil(engine,
        () -> engine.evalQuiet(F.Sum(logs.oneIdentity0(), F.list(k, from, F.CInfinity))),
        org.matheclipse.core.basic.MachineProfile.millis(PARTIAL_PRODUCT_MILLIS));
    return sum.isPresent() && sum.isFreeAST(S.Sum) && sum.isSpecialsFree() && sum.isFree(k)
        ? engine.evaluate(F.Exp(sum))
        : F.NIL;
  }

  /** Whether a linear factor of the polynomial <code>p</code> has an integer root <code>&gt;= from</code>. */
  private static boolean hasIntegerRootFrom(IExpr p, ISymbol k, IInteger from,
      EvalEngine engine) {
    IExpr factorList = engine.evaluate(F.FactorList(p));
    if (!factorList.isList()) {
      return true;
    }
    for (IExpr pair : (IAST) factorList) {
      if (pair.isList2() && !pair.first().isFree(k) && hasIntegerRootFrom(pair.first(), k, from)) {
        return true;
      }
    }
    return false;
  }

  private static IExpr productPowerFormula(IExpr powerAST, IExpr k, IExpr from, IExpr to) {
    if (from.isOne()) {
      // ((-1+variable)!)^exponent
      return F.Power(F.Factorial(to), powerAST.exponent());
    }
    return F.NIL;
  }

  /**
   * Multiply over an iterator whose step differs from <code>1</code> by reindexing it onto a step
   * of <code>1</code>, see {@link ListFunctions.Table#reindexStepIterator(IExpr, IIterator)}.
   *
   * @return the closed form or {@link F#NIL} if the reindexed product has none either
   */
  private static IExpr steppedProduct(IExpr expr, IIterator<IExpr> iterator, EvalEngine engine) {
    IAST reindexed = reindexStepIterator(expr, iterator);
    if (reindexed.isNIL() && iterator.getUpperLimit().isInfinity()
        && iterator.getLowerLimit().isInteger() && iterator.getStep().isInteger()
        && iterator.getStep().isPositive()) {
      final ISymbol j = F.Dummy("j");
      reindexed = F.list(
          F.subst(expr, iterator.getVariable(),
              F.Plus(iterator.getLowerLimit(), F.Times(iterator.getStep(), j))),
          F.list(j, F.C0, F.CInfinity));
    }
    if (reindexed.isNIL()) {
      return F.NIL;
    }
    IExpr result = engine.evalQuietNIL(F.Product(reindexed.arg1(), reindexed.arg2()));
    if (result.isPresent() && result.isFreeAST(S.Product) && result.isFreeAST(S.Sum)) {
      return result;
    }
    return F.NIL;
  }

  /**
   * Create a new Product() by removing last iterator or return result of indefinite sum case for
   * Product(a, x)
   *
   * @param ast
   * @param variable the iterator variable
   * @return
   */
  /**
   * The indefinite product <code>P(x)</code> of <code>f(x)</code> with <code>P(x+1) ==
   * f(x)*P(x)</code> and <code>P(1) == 1</code>, for a product of powers of linear factors in
   * <code>x</code>. A polynomial is factored over the Gaussian rationals first.
   *
   * @param f the expression
   * @param x the variable
   * @param factor whether a polynomial which is no product of linear factors may be factored
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>f</code> has another form
   */
  @AllowNIL
  private static IExpr indefiniteProductOfFactors(IExpr f, IExpr x, boolean factor,
      EvalEngine engine) {
    IAST factors = f.isTimes() ? (IAST) f : F.Times(f);
    IASTAppendable result = F.TimesAlloc(factors.argSize());
    for (IExpr term : factors) {
      IExpr base = term;
      IExpr exponent = F.C1;
      if (term.isPower() && term.exponent().isInteger() && term.exponent().isPositive()) {
        base = term.base();
        exponent = term.exponent();
      }
      IExpr product = base.isFree(x) ? F.Power(base, F.Plus(F.CN1, x)) : linearProduct(base, x);
      if (product.isNIL()) {
        if (!factor || !f.isPolynomial(x)) {
          return F.NIL;
        }
        // factoring a polynomial of high degree may take long; without the factors the product
        // stays unevaluated
        IExpr factored = TimeLimits.evaluateOrNil(
            F.binaryAST2(S.Factor, F.Expand(f), F.Rule(S.GaussianIntegers, S.True)),
            FACTOR_MILLIS);
        return factored.isNIL() || factored.equals(f) ? F.NIL
            : indefiniteProductOfFactors(factored, x, false, engine);
      }
      result.append(F.Power(product, exponent));
    }
    return result.oneIdentity1();
  }

  /**
   * The indefinite product <code>P(x)</code> of <code>f(x)</code> with <code>P(x+1) == f(x)*P(x)
   * </code> as the closed form of <code>Product(f(j), {j, 1, x-1})</code>.
   *
   * @return {@link F#NIL} if this product has no closed form, or is <code>0</code> or a pole for
   *         every <code>x</code>
   */
  private static @AllowNIL IExpr indefiniteAsDefiniteProduct(IExpr f, IExpr x, EvalEngine engine) {
    final ISymbol j = F.Dummy("j");
    final IExpr value = engine.evalQuiet(
        F.Product(F.subst(f, x, j), F.list(j, F.C1, F.Plus(F.CN1, x))));
    return value.isFreeAST(S.Product) && value.isFreeAST(S.Sum) && value.isSpecialsFree()
        && value.isFree(j, true) && !value.isZero() ? value : F.NIL;
  }

  /**
   * The indefinite product <code>b^(x-1)*Pochhammer(1+a/b, x-1)</code> of <code>a+b*x</code>, as a
   * quotient of <code>Gamma</code> functions if <code>1+a/b</code> is no pole.
   *
   * @return {@link F#NIL} if <code>f</code> is not linear in <code>x</code>
   */
  @AllowNIL
  private static IExpr linearProduct(IExpr f, IExpr x) {
    IExpr[] linear = f.linear(x);
    if (linear == null || linear[1].isZero() || !linear[0].isFree(x) || !linear[1].isFree(x)) {
      return F.NIL;
    }
    IExpr ratio = F.Divide(linear[0], linear[1]);
    IExpr start = F.Plus(F.C1, ratio);
    IExpr power = F.Power(linear[1], F.Plus(F.CN1, x));
    IExpr startValue = EvalEngine.get().evaluate(start);
    if (startValue.isNumber() && !(startValue.isInteger() && !startValue.isPositive())) {
      return F.Times(power, F.Gamma(F.Plus(x, ratio)), F.Power(F.Gamma(startValue), F.CN1));
    }
    return F.Times(power, F.Pochhammer(start, F.Plus(F.CN1, x)));
  }

  private static IExpr indefiniteProduct(final IAST ast, IExpr variable) {
    IExpr result = F.Power(ast.arg1(), F.Plus(F.CN1, variable));
    int argSize = ast.argSize();
    if (argSize == 2) {
      return result;
    }
    IASTAppendable newSum = ast.removeAtClone(argSize);
    newSum.set(1, result);
    return newSum;
  }

  @Override
  public int status() {
    return ImplementationStatus.EXPERIMENTAL;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }

  @Override
  public IExpr numericEval(final IAST functionList, EvalEngine engine) {
    return evaluate(functionList, engine);
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    newSymbol.setAttributes(Attribute.HOLDALL);
    setOptions(newSymbol, Sum.defaultOptions());
    newSymbol.putMessage(IPatternMatcher.SET, "div", F.stringx("Product does not converge."));
    MATCHER1 = Suppliers.memoize(ProductRules::init1);
  }
}
