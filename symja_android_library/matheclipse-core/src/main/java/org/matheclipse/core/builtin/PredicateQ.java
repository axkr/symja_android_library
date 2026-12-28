package org.matheclipse.core.builtin;

import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.annotation.AllowNIL;
import java.util.Optional;
import java.util.function.Predicate;
import org.hipparchus.linear.FieldMatrix;
import org.hipparchus.linear.FieldVector;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.eval.CompareUtil;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractCorePredicateEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.eval.util.IAssumptions;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.IPredicate;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.parser.ExprParser;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.visit.IVisitorBoolean;
import org.matheclipse.core.visit.VisitorBooleanLevelSpecification;
import org.matheclipse.parser.client.ParserConfig;

public class PredicateQ {

  /** Constructor for the unary predicate */
  // public final static AtomQ ATOMQ = new AtomQ();

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  /**
   * <code>OptionQ[e]</code>: is <code>e</code> a rule, a delayed rule, or a list - possibly
   * nested, possibly empty - of them, i.e. something which can be given as options. The name of
   * an option is a symbol or a string.
   */
  private static boolean isOptionQ(IExpr expr) {
    if (expr.isRuleAST()) {
      return expr.first().isSymbol() || expr.first().isString();
    }
    return expr.isList() && ((IAST) expr).forAll(PredicateQ::isOptionQ);
  }

  /**
   * The options <code>SameTest</code> and <code>Tolerance</code> of the matrix predicates. Two
   * elements <code>a, b</code> are the same if <code>f(a, b)</code> gives <code>True</code> for
   * <code>SameTest-&gt;f</code>, or if <code>Abs(a-b)</code> doesn't exceed
   * <code>Tolerance-&gt;t</code>. Without one of these options, which is the state of
   * {@link #isDefault()}, each predicate uses its own comparison.
   */
  private static final class MatrixQOptions {
    /** The positions behind the matrix: <code>SameTest</code> and <code>Tolerance</code>. */
    static final int MAX_OPTIONS = 2;

    /** The test function or {@link F#NIL}. */
    private final IExpr sameTest;

    /** The non-negative tolerance or <code>-1.0</code>. */
    private final double tolerance;

    /** <code>Normalized -&gt; False</code>: only mutually orthogonal columns are asked for. */
    private final boolean normalized;

    private MatrixQOptions(IExpr sameTest, double tolerance, boolean normalized) {
      this.sameTest = sameTest;
      this.tolerance = tolerance;
      this.normalized = normalized;
    }

    /**
     * Read the options from the arguments of <code>ast</code>, starting at <code>position</code>.
     *
     * @return <code>null</code> if an argument isn't one of the options or if the value of
     *         <code>Tolerance</code> isn't a non-negative number
     */
    static MatrixQOptions read(IAST ast, int position, EvalEngine engine) {
      IExpr sameTest = F.NIL;
      double tolerance = -1.0;
      boolean normalized = true;
      if (position < ast.size()) {
        OptionArgs options = new OptionArgs((ISymbol) ast.topHead(), ast, position, engine, true);
        if (options.isInvalidPosition()) {
          return null;
        }
        sameTest = options.getOptionAutomatic(S.SameTest);
        IExpr toleranceValue = options.getOptionAutomatic(S.Tolerance);
        if (toleranceValue.isPresent()) {
          IExpr value = engine.evaluate(F.N(toleranceValue));
          if (!value.isReal() || value.isNegative()) {
            return null;
          }
          tolerance = value.evalf();
        }
        normalized = !options.getOption(S.Normalized).isFalse();
      }
      return new MatrixQOptions(sameTest, tolerance, normalized);
    }

    boolean isNormalized() {
      return normalized;
    }

    /** No option changes the comparison of the elements. */
    boolean isDefault() {
      return sameTest.isNIL() && tolerance < 0.0;
    }

    /** Test if the elements are the same; use it only if not {@link #isDefault()}. */
    boolean isSame(IExpr element1, IExpr element2, EvalEngine engine) {
      if (sameTest.isPresent()) {
        return engine.evalTrue(F.binaryAST2(sameTest, element1, element2));
      }
      IExpr difference = engine.evaluate(F.Abs(F.Subtract(element1, element2)));
      if (difference.isNumericFunction()) {
        return engine.evalDouble(difference) <= tolerance;
      }
      return difference.isZero();
    }

    /** Test if the element is zero, which only depends on the element for the default options. */
    boolean isZero(IExpr element, EvalEngine engine) {
      return isDefault() ? element.isZero() : isSame(element, F.C0, engine);
    }

    /**
     * Test if <code>matrix</code> is the identity matrix of size <code>n</code>; use it only if not
     * {@link #isDefault()}.
     */
    boolean isIdentity(IExpr matrix, int n, EvalEngine engine) {
      return forAllElements(matrix, n,
          (i, j, element) -> isSame(element, i == j ? F.C1 : F.C0, engine));
    }

    /** Test if the elements off the diagonal of the <code>n x n</code> matrix are zero. */
    boolean isDiagonal(IExpr matrix, int n, EvalEngine engine) {
      return forAllElements(matrix, n, (i, j, element) -> i == j
          || (isDefault() ? S.PossibleZeroQ.ofQ(engine, element) : isSame(element, F.C0, engine)));
    }

    /** A test of the element in row <code>i</code> and column <code>j</code>. */
    private interface ElementTest {
      boolean test(int i, int j, IExpr element);
    }

    /** Test if <code>matrix</code> has the size <code>n x n</code> and all elements pass. */
    private static boolean forAllElements(IExpr matrix, int n, ElementTest test) {
      int[] dims = matrix.isMatrix();
      if (dims == null || dims[0] != n || dims[1] != n) {
        return false;
      }
      IAST rows = (IAST) matrix.normal(false);
      for (int i = 1; i <= n; i++) {
        IAST row = rows.getAST(i);
        for (int j = 1; j <= n; j++) {
          if (!test.test(i, j, row.get(j))) {
            return false;
          }
        }
      }
      return true;
    }

    /** The options of a matrix predicate. */
    static IAST defaults() {
      return F.list(F.Rule(S.SameTest, S.Automatic), F.Rule(S.Tolerance, S.Automatic));
    }

    /** The options of a predicate which tests for orthonormal columns. */
    static IAST orthogonalDefaults() {
      return F.list(F.Rule(S.Normalized, S.True), F.Rule(S.SameTest, S.Automatic),
          F.Rule(S.Tolerance, S.Automatic));
    }
  }

  /**
   * The expected argument numbers of a matrix predicate with at most <code>positional</code>
   * arguments in front of the options of {@link MatrixQOptions}.
   */
  private static int[] matrixQArgSize(int positional) {
    return new int[] {1, positional + MatrixQOptions.MAX_OPTIONS};
  }

  private static class Initializer {

    private static void init() {
      S.AntisymmetricMatrixQ.setEvaluator(new AntisymmetricMatrixQ());
      S.AntihermitianMatrixQ.setEvaluator(new AntihermitianMatrixQ());
      S.ArrayQ.setEvaluator(new ArrayQ());
      S.AssociationQ.setPredicateQ(x -> x.isAssociation());
      S.AtomQ.setPredicateQ(x -> x.isAtom());
      S.BooleanQ.setPredicateQ(x -> x.isTrue() || x.isFalse());
      S.ByteArrayQ.setPredicateQ(WXFFunctions::isByteArray);
      S.CompositeQ.setEvaluator(new CompositeQ());
      S.DiagonalMatrixQ.setEvaluator(new DiagonalMatrixQ());
      S.DigitQ.setEvaluator(new DigitQ());
      S.EvenQ.setEvaluator(new EvenQ());
      S.ExactNumberQ.setPredicateQ(x -> x.isExactNumber());
      // $Failed, $Aborted and a Failure[...] object are failures; a Missing[...] is not
      S.FailureQ.setPredicateQ(
          x -> x == S.$Failed || x == S.$Aborted || x.isAST(S.Failure));
      S.FreeQ.setEvaluator(new FreeQ());
      S.HermitianMatrixQ.setEvaluator(new HermitianMatrixQ());
      S.IndefiniteMatrixQ.setEvaluator(new IndefiniteMatrixQ());
      S.InexactNumberQ.setPredicateQ(x -> x.isInexactNumber() || x.isOutOfRange());
      S.IntegerQ.setPredicateQ(x -> x.isInteger());
      S.ListQ.setPredicateQ(x -> x.isList());
      S.LowerTriangularMatrixQ.setEvaluator(new LowerTriangularMatrixQ());
      S.MachineNumberQ.setPredicateQ(x -> x.isMachineNumber());
      S.OptionQ.setPredicateQ(PredicateQ::isOptionQ);
      S.MatchQ.setEvaluator(new MatchQ());
      S.MatrixQ.setEvaluator(new MatrixQ());
      S.MemberQ.setEvaluator(new MemberQ());
      // any expression whose head is Missing, whatever it carries: Missing[],
      // Missing["reason"] and Missing["KeyAbsent", key] are all missing
      S.MissingQ.setPredicateQ(x -> x.isAST(S.Missing));
      S.NegativeDefiniteMatrixQ.setEvaluator(new DefiniteMatrixQ(-1, false));
      S.NegativeSemidefiniteMatrixQ.setEvaluator(new DefiniteMatrixQ(-1, true));
      S.NotListQ.setPredicateQ(x -> !x.isList());
      S.NormalMatrixQ.setEvaluator(new NormalMatrixQ());
      S.NameQ.setEvaluator(new NameQ());
      S.NumberQ.setPredicateQ(x -> x.isNumber() || x.isOutOfRange());
      S.NumericQ.setPredicateQ(x -> x.isNumericFunction() || x.isOutOfRange());
      S.OddQ.setEvaluator(new OddQ());
      S.OrthogonalMatrixQ.setEvaluator(new OrthogonalMatrixQ());
      S.PossibleZeroQ.setEvaluator(new PossibleZeroQ());
      S.PositiveDefiniteMatrixQ.setEvaluator(new DefiniteMatrixQ(1, false));
      S.PositiveSemidefiniteMatrixQ.setEvaluator(new DefiniteMatrixQ(1, true));
      S.PrimeQ.setEvaluator(new PrimeQ());
      S.QuantityQ.setEvaluator(new QuantityQ());
      S.RealValuedNumberQ.setEvaluator(new RealValuedNumberQ());
      S.RealValuedNumericQ.setEvaluator(new RealValuedNumericQ());
      S.SparseArrayQ.setEvaluator(new SparseArrayQ());
      S.SpecialsFreeQ.setEvaluator(new SpecialsFreeQ());
      S.SquareMatrixQ.setEvaluator(new SquareMatrixQ());
      S.StringQ.setPredicateQ(x -> x.isString());
      S.SymbolQ.setPredicateQ(x -> x.isSymbol());
      S.SymmetricMatrixQ.setEvaluator(new SymmetricMatrixQ());
      S.SyntaxQ.setEvaluator(new SyntaxQ());
      S.UnitaryMatrixQ.setEvaluator(new UnitaryMatrixQ());
      S.UpperTriangularMatrixQ.setEvaluator(new UpperTriangularMatrixQ());
      S.ValueQ.setEvaluator(new ValueQ());
      S.VectorQ.setEvaluator(new VectorQ());
    }
  }

  /**
   *
   *
   * <pre>
   * AntihermitianMatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a anti hermitian matrix.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Skew-Hermitian_matrix">Wikipedia - Skew-Hermitian
   * matrix</a>
   * </ul>
   */
  private static final class AntihermitianMatrixQ extends SymmetricMatrixQ {

    @Override
    protected IExpr mirrored(IExpr expr) {
      return F.Times(F.CN1, F.Conjugate(expr));
    }

    @Override
    protected boolean compareElements(IExpr expr1, IExpr expr2, EvalEngine engine) {
      if (expr1.isNumber() && expr2.isNumber()) {
        return isSameNumber(expr1.conjugate().negate(), expr2, engine);
      }
      return S.Equal.ofQ(engine, F.Times(F.CN1, F.Conjugate(expr1)), expr2);
    }
  }

  /**
   *
   *
   * <pre>
   * AntisymmetricMatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a anti symmetric matrix.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Skew-symmetric_matrix">Wikipedia - Skew-symmetric
   * matrix</a>
   * </ul>
   */
  private static final class AntisymmetricMatrixQ extends SymmetricMatrixQ {

    @Override
    protected IExpr mirrored(IExpr expr) {
      return F.Times(F.CN1, expr);
    }

    @Override
    protected boolean compareElements(IExpr expr1, IExpr expr2, EvalEngine engine) {
      if (expr1.isNumber() && expr2.isNumber()) {
        return isSameNumber(expr1.negate(), expr2, engine);
      }
      return S.Equal.ofQ(engine, F.Times(F.CN1, expr1), expr2);
    }
  }

  /**
   *
   *
   * <pre>
   * 'ArrayQ(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * tests whether expr is a full array.
   *
   * </blockquote>
   *
   * <pre>
   * 'ArrayQ(expr, pattern)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * also tests whether the array depth of expr matches pattern.
   *
   * </blockquote>
   *
   * <pre>
   * 'ArrayQ(expr, pattern, test)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * furthermore tests whether <code>test</code> yields <code>True</code> for all elements of expr.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ArrayQ(a)
   * False
   * &gt;&gt; ArrayQ({a})
   * True
   * &gt;&gt; ArrayQ({{{a}},{{b,c}}})
   * False
   * &gt;&gt; ArrayQ({{a, b}, {c, d}}, 2, SymbolQ)
   * True
   * </pre>
   */
  private static final class ArrayQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    /**
     * Determine the depth of the given expression <code>expr</code> which should be a full array of
     * (possibly nested) lists. Return <code>-1</code> if the expression isn't a full array.
     *
     * @param expr
     * @param depth start depth of the full array
     * @param predicate an optional <code>Predicate</code> which would be applied to all elements
     *        which aren't lists.
     * @return <code>-1</code> if the expression isn't a full array.
     */
    private static int determineDepth(final IExpr expr, int depth, Predicate<IExpr> predicate) {
      int resultDepth = depth;
      if (expr.isSparseArray()) {
        ISparseArray sparseArray = (ISparseArray) expr;
        int[] dims = sparseArray.getDimension();
        if (dims == null) {
          return -1;
        }
        if (predicate != null) {
          if (!sparseArray.forAll(predicate)) {
            return -1;
          }
        }
        return depth + dims.length;
      } else if (expr.isList()) {
        IAST ast = (IAST) expr;
        int size = ast.size();
        if (size == 1) {
          return depth;
        }
        IExpr arg1AST = ast.arg1();
        boolean isList = arg1AST.isList();
        int arg1Size = 0;
        if (isList) {
          arg1Size = ((IAST) ast.arg1()).size();
        }
        resultDepth = determineDepth(arg1AST, depth + 1, predicate);
        if (resultDepth < 0) {
          return -1;
        }
        int tempDepth;
        for (int i = 2; i < size; i++) {
          if (isList) {
            if (!ast.get(i).isList()) {
              return -1;
            }
            if (arg1Size != ((IAST) ast.get(i)).size()) {
              return -1;
            }
            tempDepth = determineDepth(ast.get(i), depth + 1, predicate);
            if (tempDepth < 0 || tempDepth != resultDepth) {
              return -1;
            }
          } else {
            if (ast.get(i).isList()) {
              return -1;
            }
            if (predicate != null) {
              if (!predicate.test(ast.get(i))) {
                return -1;
              }
            }
          }
        }
        return resultDepth;
      }
      if (predicate != null) {
        if (!predicate.test(expr)) {
          return -1;
        }
      }
      return resultDepth;
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a QuantityArray is the array it stands for, not its two arguments
      final IExpr arg1 =
          QuantityFunctions.normalizeQuantityArray(engine.evaluate(ast.arg1()));
      Predicate<IExpr> test = null;
      final int argSize = ast.argSize();
      if ((argSize >= 3)) {
        final IExpr testArg3 = engine.evaluate(ast.arg3());
        test = x -> engine.evalTrue(testArg3, x);
      }
      int depth = determineDepth(arg1, 0, test);
      if (depth >= 0) {
        if ((argSize >= 2)) {
          // Match the depth with the second argument
          final IPatternMatcher matcher = engine.evalPatternMatcher(ast.arg2());
          if (!matcher.test(F.ZZ(depth), engine)) {
            return S.False;
          }
        }
        return S.True;
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static final class CompositeQ extends AbstractFunctionEvaluator {

    /** A Gaussian integer which is neither a unit nor zero nor a Gaussian prime. */
    private static IExpr gaussianCompositeQ(IExpr n, EvalEngine engine) {
      if (!n.isInteger() && !(n.isComplex() && n.re().isInteger() && n.im().isInteger())) {
        return S.False;
      }
      if (engine.evaluate(F.LessEqual(F.Abs(n), F.C1)).isTrue()) {
        return S.False;
      }
      return F.booleSymbol(!engine
          .evaluate(F.binaryAST2(S.PrimeQ, n, F.Rule(S.GaussianIntegers, S.True))).isTrue());
    }

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      if (ast.isAST2()) {
        final OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
        if (options.isInvalidPosition(1)) {
          return options.printNonopt(ast, 1, engine);
        }
        if (options.isTrue(S.GaussianIntegers)) {
          return gaussianCompositeQ(arg1, engine);
        }
      }
      if (!arg1.isInteger()) {
        return S.False;
      }
      IInteger p = (IInteger) arg1;
      if (p.isNegative()) {
        p = p.negate();
      }
      if (p.isLT(F.C4)) {
        return S.False;
      }
      return p.isProbablePrime() ? S.False : S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, F.list(F.Rule(S.GaussianIntegers, S.False)));
    }

  }

  /** The matrix scan of {@link LowerTriangularMatrixQ}, with only the k-th diagonal non-zero. */
  private static class DiagonalMatrixQ extends LowerTriangularMatrixQ {

    @Override
    protected boolean isZeroPosition(int row, int column, int diagonal) {
      return (long) row + diagonal != column;
    }
  }

  /**
   *
   *
   * <pre>
   * DigitQ(str)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>str</code> is a string which contains only digits.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; DigitQ("1234")
   * True
   * </pre>
   */
  private static final class DigitQ extends AbstractCorePredicateEvaluator
      implements Predicate<IExpr>, IPredicate, IEvaluatedArguments {

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      if (arg1 instanceof IStringX) {
        return test(arg1);
      }
      return false;
    }

    @Override
    public boolean test(final IExpr obj) {
      if (obj instanceof IStringX) {
        final String str = obj.toString();
        char ch;
        for (int i = 0; i < str.length(); i++) {
          ch = str.charAt(i);
          if (!((ch >= '0') && (ch <= '9'))) {
            return false;
          }
        }
        return true;
      }
      return false;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   * Parity predicate with the <code>GaussianIntegers</code> option: with
   * <code>GaussianIntegers-&gt;True</code> the real and imaginary parts of a Gaussian integer
   * decide, otherwise the plain integer test.
   */
  private abstract static class GaussianParityQ extends AbstractCorePredicateEvaluator
      implements Predicate<IExpr>, IPredicate, IEvaluatedArguments {

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine, OptionArgs options) {
      IExpr option = options.getOption(S.GaussianIntegers);
      if (!option.isTrue()) {
        return evalArg1Boole(arg1, engine);
      }
      Optional<IInteger[]> reImParts = arg1.gaussianIntegers();
      if (reImParts.isEmpty()) {
        return false;
      }
      IInteger[] gaussian = reImParts.get();
      return gaussianParity(gaussian[0], gaussian[1]);
    }

    /** The parity test of the Gaussian integer <code>re + I*im</code>. */
    protected abstract boolean gaussianParity(IInteger re, IInteger im);

    @Override
    public IExpr evaluate(final IAST ast, final EvalEngine engine) {
      if (ast.isAST2()) {
        IExpr arg2 = engine.evaluate(ast.arg2());
        if (!arg2.isRuleAST() && !(arg2.isList() && ((IAST) arg2).forAll(x -> x.isRuleAST()))) {
          // the second argument can only hold options: EvenQ(2, 3) stays unevaluated
          return Errors.printArgMessage(ast, IFunctionEvaluator.ARGS_1_1, engine);
        }
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
    }
  }

  /**
   *
   *
   * <pre>
   * EvenQ(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>x</code> is even, and <code>False</code> otherwise.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; EvenQ(4)
   * True
   * &gt;&gt; EvenQ(-3)
   * False
   * &gt;&gt; EvenQ(n)
   * False
   * </pre>
   */
  private static final class EvenQ extends GaussianParityQ {

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      return arg1.isEvenResult();
    }

    @Override
    protected boolean gaussianParity(IInteger re, IInteger im) {
      // zero is even, so a real or an imaginary Gaussian integer needs no case of its own
      return re.isEven() && im.isEven();
    }

    @Override
    public boolean test(final IExpr expr) {
      return (expr.isInteger()) && ((IInteger) expr).isEven();
    }
  }

  /**
   *
   *
   * <pre>
   * FreeQ(`expr`, `x`)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns 'True' if <code>expr</code> does not contain the expression <code>x</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FreeQ(y, x)
   * True
   * &gt;&gt; FreeQ(a+b+c, a+b)
   * False
   * &gt;&gt; FreeQ({1, 2, a^(a+b)}, Plus)
   * False
   * &gt;&gt; FreeQ(a+b, x_+y_+z_)
   * True
   * &gt;&gt; FreeQ(a+b+c, x_+y_+z_)
   * False
   * &gt;&gt; FreeQ(x_+y_+z_)(a+b)
   * True
   * </pre>
   */
  private static final class FreeQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public boolean isEvaluatedArgument(IAST ast, int position) {
      // the pattern is left to the function; the only argument of the operator form is one, unless
      // it has no pattern objects, like a variable which may stand for a Sequence(...)
      return position == 1 && (ast.argSize() >= 2 || ast.arg1().isFreeOfPatterns());
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // a list of options in the place of the level specification or after it
      ast = AbstractFunctionEvaluator.spliceOptionList(ast, 3, engine);
      if (ast.isAST2()) {
        IExpr a1 = ast.arg1();
        IExpr a2 = ast.arg2();
        return IExpr.freeQ(a1, a2, engine);
      }
      if (ast.argSize() == 3 || ast.argSize() == 4) {
        // FreeQ(expr, form, levelspec), FreeQ(expr, form, Heads->False) or both
        IExpr levelSpec = null;
        boolean heads = true;
        for (int i = 3; i < ast.size(); i++) {
          IExpr arg = engine.evaluate(ast.get(i));
          if (arg.isRuleAST() && arg.first() == S.Heads) {
            if (!arg.second().isTrue() && !arg.second().isFalse()) {
              return F.NIL;
            }
            heads = arg.second().isTrue();
          } else if (levelSpec == null && i == 3) {
            levelSpec = arg;
          } else {
            return F.NIL;
          }
        }
        IExpr expr = engine.evaluate(ast.arg1());
        IExpr form = engine.evalPattern(ast.arg2());
        if (levelSpec == null) {
          levelSpec = F.list(F.C0, F.CInfinity);
        }
        // the parts of an Orderless expression count, as without a level specification
        final Predicate<IExpr> matcher = Predicates.toFreeQ(form);
        final boolean includeHeads = heads;
        Predicate<IExpr> occurs = x -> matcher.test(x)
            || (x.isNumber() && IExpr.containsNumberWithHead(x, form, includeHeads));
        if (!expr.isASTOrAssociation()) {
          // an atom has only its level 0, which is also its level -1: FreeQ(x, x, {1}) is True
          return F.booleSymbol(!atomLevelIncluded(levelSpec) || !occurs.test(expr));
        }
        // All is the levels 0 to Infinity: the expression itself counts - FreeQ(f(x), f(x), All)
        // is False - where the visitor would read All as Infinity, from level 1
        IVisitorBoolean level = new VisitorBooleanLevelSpecification(occurs,
            levelSpec == S.All ? F.list(F.C0, F.CInfinity) : levelSpec, heads, engine);
        return F.booleSymbol(!expr.accept(level));
      }
      return F.NIL;
    }

    /**
     * Whether the level specification includes the only level of an atom: level 0, which for its
     * depth 1 is also level -1. <code>n</code> and <code>Infinity</code> start at level 1,
     * <code>All</code>, <code>{0}</code>, <code>{-1}</code> and <code>{0, n}</code> include it.
     */
    private static boolean atomLevelIncluded(IExpr levelSpec) {
      if (levelSpec == S.All) {
        return true;
      }
      if (!levelSpec.isList()) {
        // n and Infinity mean the levels 1 to n
        return false;
      }
      IAST list = (IAST) levelSpec;
      if (list.argSize() < 1 || list.argSize() > 2) {
        return false;
      }
      double from = atomLevel(list.arg1());
      double to = list.argSize() == 2 ? atomLevel(list.arg2()) : from;
      return from <= 0.0 && 0.0 <= to;
    }

    /** A level of an atom as a positive level: -1 is level 0 of a depth 1 expression. */
    private static double atomLevel(IExpr level) {
      if (level.isInfinity()) {
        return Double.POSITIVE_INFINITY;
      }
      int n = level.toIntDefault();
      if (F.isNotPresent(n)) {
        return Double.NaN;
      }
      return n < 0 ? n + 1 : n;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4_1;
    }
  }

  /**
   *
   *
   * <pre>
   * HermitianMatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a hermitian matrix.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Hermitian_matrix">Wikipedia - Hermitian matrix</a>
   * </ul>
   */
  private static final class HermitianMatrixQ extends SymmetricMatrixQ {

    @Override
    protected IExpr mirrored(IExpr expr) {
      return F.Conjugate(expr);
    }

    @Override
    protected boolean compareElements(IExpr expr1, IExpr expr2, EvalEngine engine) {
      if (expr1.isNumber() && expr2.isNumber()) {
        return isSameNumber(expr1.conjugate(), expr2, engine);
      }
      return S.Equal.ofQ(engine, F.Conjugate(expr1), expr2);
    }
  }

  private static class LowerTriangularMatrixQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = ast.arg1();
      int[] dims = arg1.isMatrix();
      if (dims == null) {
        // no square matrix
        return S.False;
      }

      int diagonal = 0;
      int optionPosition = 2;
      if (ast.size() > 2 && !ast.arg2().isRuleAST() && !ast.arg2().isListOfRules()) {
        int k = ast.arg2().toMachineInt();
        if (F.isNotPresent(k)) {
          if (ast.arg2().isNumber()) {
            // `1` is not a machine-sized integer.
            return Errors.printMessage(ast.topHead(), "nmint", F.list(ast.arg2()), engine);
          }
          return F.NIL;
        }
        diagonal = k;
        optionPosition = 3;
      }
      MatrixQOptions options = MatrixQOptions.read(ast, optionPosition, engine);
      if (options == null) {
        return F.NIL;
      }
      if (arg1 instanceof SparseArrayExpr) {
        final int k = diagonal;
        return F.booleSymbol(((SparseArrayExpr) arg1).forAllMatrixPositions(
            (i, j) -> isZeroPosition(i, j, k), x -> options.isZero(x, engine)));
      }
      IAST matrix = (IAST) arg1.normal(false);
      for (int i = 1; i <= dims[0]; i++) {
        IAST row = matrix.getAST(i);
        for (int j = 1; j <= dims[1]; j++) {
          if (isZeroPosition(i, j, diagonal) && !options.isZero(row.get(j), engine)) {
            return S.False;
          }
        }
      }
      return S.True;
    }

    /** Test if the element at the given position has to be zero. */
    protected boolean isZeroPosition(int row, int column, int diagonal) {
      return (long) row + diagonal < column;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(2);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.defaults());
    }
  }

  /**
   *
   *
   * <pre>
   * MatchQ(expr, form)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * tests whether <code>expr</code> matches <code>form</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MatchQ(123, _Integer)
   * True
   *
   * &gt;&gt; MatchQ(123, _Real)
   * False
   *
   * &gt;&gt; MatchQ(_Integer)[123]
   * True
   * </pre>
   */
  private static final class MatchQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public boolean isEvaluatedArgument(IAST ast, int position) {
      // the pattern is left to the function; the only argument of the operator form is one, unless
      // it has no pattern objects, like a variable which may stand for a Sequence(...)
      return position == 1 && (ast.argSize() >= 2 || ast.arg1().isFreeOfPatterns());
    }

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      if ((ast.isAST2())) {
        IExpr arg1 = ast.arg1();
        IPatternMatcher matcher = engine.evalPatternMatcher(ast.arg2());
        if (arg1.isUnevaluated()) {
          // Unevaluated[expr] tests expr as it is written
          return F.booleSymbol(matcher.test(arg1.first(), engine));
        }
        // only the value is tested: a symbol whose value is an expression is no _Symbol
        return F.booleSymbol(matcher.test(engine.evaluate(arg1), engine));
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  /**
   *
   *
   * <pre>
   * MatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a list of equal-length lists.
   *
   * </blockquote>
   *
   * <pre>
   * MatrixQ[m, f]
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * only returns <code>True</code> if <code>f(x)</code> returns <code>True</code> for each element
   * <code>x</code> of the matrix <code>m</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MatrixQ({{1, 3}, {4.0, 3/2}}, NumberQ)
   * True
   * </pre>
   */
  private static final class MatrixQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // a QuantityArray is measured as the array it stands for, not as its two arguments
      final IExpr arg1 =
          QuantityFunctions.normalizeQuantityArray(engine.evaluate(ast.arg1()));
      int[] dims = arg1.isMatrix();
      if (dims == null) {
        return S.False;
      }

      if (ast.isAST1()) {
        return S.True;
      }
      if (ast.isAST2()) {
        final IASTAppendable temp = elementTest(ast, engine);
        if (temp == null) {
          // TODO SparseArray
          return F.NIL;
        }
        if (arg1.isAST()) {
          IAST matrix = (IAST) arg1;
          return F.booleSymbol(matrix.forAll(row -> allElementsTrue((IAST) row, temp, engine)));
        } else {
          return F.booleSymbol(((ISparseArray) arg1).forAll(x -> {
            temp.set(1, x);
            return engine.evalTrue(temp);
          }));
        }
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}
  }

  /**
   *
   *
   * <pre>
   * MemberQ(list, pattern)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if pattern matches any element of <code>list</code>, or <code>
   * False</code> otherwise.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MemberQ({a, b, c}, b)
   * True
   * &gt;&gt; MemberQ({a, b, c}, d)
   * False
   * &gt;&gt; MemberQ({"a", b, f(x)}, _?NumericQ)
   * False
   * &gt;&gt; MemberQ(_List)({{}})
   * True
   * </pre>
   */
  private static final class MemberQ extends AbstractFunctionOptionEvaluator implements IPredicate {

    @Override
    public int emptyOptionListPosition() {
      // no level specification is an empty list
      return 3;
    }

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      boolean includeHeads = option[0].isTrue();
      final IExpr arg1 = ast.arg1();
      if (arg1.isASTOrAssociation()) {
        final IExpr arg2 = ast.arg2();
        if (argSize == 2 && !includeHeads) {
          return F.booleSymbol(arg1.isMember(arg2, includeHeads, null));
        }
        Predicate<IExpr> memberQ = Predicates.toMemberQ(arg2);
        // with heads a rational or complex number shows its head at its own level
        Predicate<IExpr> predicate = includeHeads
            ? x -> memberQ.test(x) || ((x.isFraction() || x.isComplex()) && memberQ.test(x.head()))
            : memberQ;
        if (argSize == 2) {
          IVisitorBoolean level =
              new VisitorBooleanLevelSpecification(predicate, F.C1, includeHeads, engine);
          return F.booleSymbol(arg1.accept(level));
        }
        IVisitorBoolean level =
            new VisitorBooleanLevelSpecification(predicate, ast.arg3(), includeHeads, engine);
        return F.booleSymbol(arg1.accept(level));
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  private static final class NameQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isString()) {
        arg1 = engine.evaluate(ast.arg1());
      }

      if (ast.isAST2()
          && !(ast.arg2().isRuleAST() && ast.arg2().first() == S.ResolveContextAliases)) {
        return F.NIL;
      }
      if (arg1.isString()) {
        return F.booleSymbol(F.hasSymbol(arg1.toString(), engine));
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * The eigenvalues of a Hermitian matrix.
   *
   * @return {@link F#NIL} if they cannot be determined
   */
  private static IAST hermitianEigenvalues(IExpr matrix, EvalEngine engine) {
    IExpr eigenvalues = engine.evaluate(F.Eigenvalues(matrix));
    return eigenvalues.isList() && eigenvalues.argSize() > 0 ? (IAST) eigenvalues : F.NIL;
  }

  /**
   * The eigenvalue is zero, for an inexact number within the tolerance. Without the option
   * <code>Tolerance</code> a machine number is also zero, if it isn't larger than the rounding error
   * of the numerical eigenvalues.
   *
   * @param roundingError see {@link #eigenvalueRoundingError(IAST)}
   */
  private static boolean isZeroEigenvalue(IExpr eigenvalue, double roundingError,
      MatrixQOptions options, EvalEngine engine) {
    if (!options.isDefault()) {
      return options.isZero(eigenvalue, engine);
    }
    return eigenvalue.isPossibleZero(true) //
        || (eigenvalue instanceof Num && Math.abs(eigenvalue.evalf()) <= roundingError);
  }

  /** The relative size up to which a machine number counts as a rounding error, 2.2*10^-14. */
  private static final double MACHINE_ROUNDING_ERROR = 100.0 * Math.ulp(1.0);

  /**
   * The rounding error of the machine eigenvalues of a Hermitian matrix,
   * {@link #MACHINE_ROUNDING_ERROR} relative to the largest absolute eigenvalue. A zero eigenvalue
   * of a singular matrix comes out as a number below this size with a random sign. The eigenvalues
   * of a diagonal matrix are compared in the same way.
   */
  private static double eigenvalueRoundingError(IAST eigenvalues) {
    double max = 0.0;
    for (IExpr eigenvalue : eigenvalues) {
      if (eigenvalue instanceof Num) {
        max = Math.max(max, Math.abs(eigenvalue.evalf()));
      }
    }
    return MACHINE_ROUNDING_ERROR * max;
  }

  /**
   * The Hermitian matrix predicates on the signs of the eigenvalues. All of them have the sign
   * <code>sign</code>, or are also zero for a semidefinite matrix. An eigenvalue whose sign cannot
   * be decided does not reject the matrix.
   *
   * <p>
   * A definite matrix requires the strict sign, so a tiny inexact eigenvalue of the right sign
   * passes without the option <code>Tolerance</code>. A semidefinite matrix takes an inexact
   * eigenvalue of the wrong sign, which is zero within the tolerance, as zero.
   */
  private static final class DefiniteMatrixQ extends AbstractFunctionEvaluator
      implements IPredicate {
    /** <code>1</code> for a positive and <code>-1</code> for a negative (semi)definite matrix. */
    private final int sign;

    /** Whether eigenvalues may be zero. */
    private final boolean semidefinite;

    DefiniteMatrixQ(int sign, boolean semidefinite) {
      this.sign = sign;
      this.semidefinite = semidefinite;
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      // a (semi)definite matrix must be Hermitian (and thus square)
      IASTAppendable hermitianTest = F.ast(S.HermitianMatrixQ, ast.argSize());
      hermitianTest.appendArgs(ast);
      if (!engine.evalTrue(hermitianTest)) {
        return S.False;
      }
      // the eigenvalues of a Hermitian matrix are real
      IAST eigenvalues = hermitianEigenvalues(ast.arg1(), engine);
      if (eigenvalues.isNIL()) {
        return S.False;
      }
      double roundingError = semidefinite ? eigenvalueRoundingError(eigenvalues) : 0.0;
      for (IExpr eigenvalue : eigenvalues) {
        if (semidefinite) {
          boolean wrongSign =
              sign > 0 ? eigenvalue.isNegativeResult() : eigenvalue.isPositiveResult();
          if (wrongSign && !isZeroEigenvalue(eigenvalue, roundingError, options, engine)) {
            return S.False;
          }
        } else if (sign > 0 ? eigenvalue.isNonPositiveResult()
            : eigenvalue.isNonNegativeResult()) {
          return S.False;
        } else if (!options.isDefault() && options.isZero(eigenvalue, engine)) {
          return S.False;
        }
      }
      return S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.defaults());
    }
  }

  /**
   * A square matrix is indefinite, if the quadratic form of its Hermitian part
   * <code>(m+ConjugateTranspose(m))/2</code> takes positive and negative values, which means that
   * the Hermitian part has a positive and a negative eigenvalue.
   */
  private static final class IndefiniteMatrixQ extends AbstractFunctionEvaluator
      implements IPredicate {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      IExpr matrix = ast.arg1();
      int[] dims = matrix.isMatrix();
      if (dims == null || dims[0] != dims[1]) {
        return S.False;
      }
      IAST eigenvalues = hermitianEigenvalues(
          engine.evaluate(F.Times(F.C1D2, F.Plus(matrix, F.ConjugateTranspose(matrix)))), engine);
      if (eigenvalues.isNIL()) {
        return S.False;
      }
      boolean positive = false;
      boolean negative = false;
      double roundingError = eigenvalueRoundingError(eigenvalues);
      for (IExpr eigenvalue : eigenvalues) {
        if (!isZeroEigenvalue(eigenvalue, roundingError, options, engine)) {
          positive |= eigenvalue.isPositiveResult();
          negative |= eigenvalue.isNegativeResult();
        }
      }
      return F.booleSymbol(positive && negative);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.defaults());
    }
  }

  private static final class NormalMatrixQ extends AbstractEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      IExpr expr = ast.arg1();
      if (isSquareMatrix(expr)) {
        IExpr conjugateTransposeD = engine.evaluate(F.ConjugateTranspose(expr));
        if (isSquareMatrix(conjugateTransposeD)) {
          IExpr lhs = LinearAlgebraUtil.dotTogether(engine, expr, conjugateTransposeD);
          IExpr rhs = LinearAlgebraUtil.dotTogether(engine, conjugateTransposeD, expr);
          if (lhs.equals(rhs)) {
            return S.True;
          }
          return F.booleSymbol(!options.isDefault() && isSameMatrix(lhs, rhs, options, engine));
        }
      }
      return F.False;
    }

    private static boolean isSameMatrix(IExpr matrix1, IExpr matrix2, MatrixQOptions options,
        EvalEngine engine) {
      int[] dims = matrix1.isMatrix();
      if (dims == null) {
        return false;
      }
      IAST rows1 = (IAST) matrix1.normal(false);
      IAST rows2 = (IAST) matrix2.normal(false);
      for (int i = 1; i <= dims[0]; i++) {
        for (int j = 1; j <= dims[1]; j++) {
          if (!options.isSame(rows1.getPart(i, j), rows2.getPart(i, j), engine)) {
            return false;
          }
        }
      }
      return true;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.defaults());
    }
  }

  /**
   *
   *
   * <pre>
   * OddQ(x)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>x</code> is odd, and <code>False</code> otherwise.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; OddQ(-3)
   * True
   *
   * &gt;&gt; OddQ(0)
   * False
   * </pre>
   */
  private static final class OddQ extends GaussianParityQ {

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      return arg1.isInteger() && ((IInteger) arg1).isOdd();
    }

    @Override
    protected boolean gaussianParity(IInteger re, IInteger im) {
      // exactly one odd part; zero is even, so a real or an imaginary Gaussian integer needs no
      // case of its own
      return re.isOdd() != im.isOdd();
    }

    @Override
    public boolean test(final IExpr expr) {
      return expr.isInteger() && ((IInteger) expr).isOdd();
    }
  }

  private static final class QuantityQ extends AbstractCorePredicateEvaluator
      implements Predicate<IExpr>, IPredicate, IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, final EvalEngine engine) {
      if (ast.isAST2()) {
        // QuantityQ(expr, dims) additionally tests the unit dimensions
        IExpr arg1 = engine.evaluate(ast.arg1());
        if (!test(arg1)) {
          return S.False;
        }
        java.util.Map<String, org.matheclipse.core.interfaces.IRational> expected =
            org.matheclipse.core.units.Units.dimensionSpec(engine.evaluate(ast.arg2()));
        if (expected == null) {
          return S.False;
        }
        java.util.Map<String, org.matheclipse.core.interfaces.IRational> actual =
            org.matheclipse.core.units.Units.dimensions(((IAST) arg1).arg2());
        return F.booleSymbol(actual != null && actual.equals(expected));
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      return test(arg1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {}

    @Override
    public boolean test(final IExpr expr) {
      return expr.isQuantity()
          && org.matheclipse.core.units.Units.isKnownUnit(((IAST) expr).arg2());
    }
  }

  /**
   * The expression is zero, for the difference of an entry of <code>ConjugateTranspose(m).m</code>
   * and the identity matrix. An inexact number within the tolerance is the rounding error of the
   * matrix or of the product.
   *
   * @param tolerance see {@link #roundingError(IExpr)}
   */
  private static boolean isZeroEntry(IExpr expr, double tolerance, EvalEngine engine) {
    IExpr value = engine.evaluate(expr);
    return value.isInexactNumber() ? ((INumber) value).isZero(tolerance)
        : S.PossibleZeroQ.ofQ(engine, value);
  }

  /**
   * The size up to which an entry of the product of an inexact matrix with its transposed one is a
   * rounding error: {@link #MACHINE_ROUNDING_ERROR} for machine numbers and the last two digits for
   * numbers with a higher precision.
   */
  private static double roundingError(IExpr matrix) {
    long precision = matrix.determinePrecision(false);
    return precision > ParserConfig.MACHINE_PRECISION ? Math.pow(10.0, 2.0 - precision)
        : MACHINE_ROUNDING_ERROR;
  }

  private static final class OrthogonalMatrixQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      final IExpr arg1 = engine.evaluate(ast.arg1());
      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      int[] dims = arg1.isMatrix();
      if (dims == null) {
        // no square matrix
        return S.False;
      }
      IExpr identityMatrix = F.NIL;
      int[] identityMatrixDims = null;
      IExpr transposed = engine.evaluate(F.Transpose(arg1));
      if (dims[0] >= dims[1]) {
        identityMatrix = LinearAlgebraUtil.dotTogether(engine, transposed, arg1);
        identityMatrixDims = identityMatrix.isMatrix();
        if (identityMatrixDims == null || identityMatrixDims[0] != dims[1]
            || identityMatrixDims[1] != dims[1]) {
          return S.False;
        }
      } else {
        identityMatrix = LinearAlgebraUtil.dotTogether(engine, arg1, transposed);
        identityMatrixDims = identityMatrix.isMatrix();
        if (identityMatrixDims == null || identityMatrixDims[0] != dims[0]
            || identityMatrixDims[1] != dims[0]) {
          return S.False;
        }
      }
      if (!options.isNormalized()) {
        return F.booleSymbol(options.isDiagonal(identityMatrix, identityMatrixDims[0], engine));
      }
      if (!options.isDefault()) {
        return F.booleSymbol(options.isIdentity(identityMatrix, identityMatrixDims[0], engine));
      }
      final double tolerance = roundingError(arg1);
      if (identityMatrix.isAST()) {
        IAST matrix = (IAST) identityMatrix;
        for (int i = 1; i <= identityMatrixDims[0]; i++) {
          IAST row = (IAST) matrix.get(i);
          for (int j = 1; j <= identityMatrixDims[1]; j++) {
            final IExpr expr = row.get(j);
            if (i == j) {
              if (!isZeroEntry(F.Plus(F.CN1, expr), tolerance, engine)) {
                return S.False;
              }
            } else {
              if (!isZeroEntry(expr, tolerance, engine)) {
                return S.False;
              }
            }
          }
        }
      } else {
        FieldMatrix<IExpr> matrix = Convert.list2Matrix(identityMatrix);
        if (matrix != null) {
          for (int i = 0; i < dims[0]; i++) {
            for (int j = 0; j < dims[1]; j++) {
              final IExpr expr = matrix.getEntry(i, j);
              if (i == j) {
                if (!isZeroEntry(F.Plus(F.CN1, expr), tolerance, engine)) {
                  return S.False;
                }
              } else {
                if (!isZeroEntry(expr, tolerance, engine)) {
                  return S.False;
                }
              }
            }
          }
          return S.True;
        }
      }
      return S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(2);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.orthogonalDefaults());
    }
  }

  /**
   *
   *
   * <pre>
   * PossibleZeroQ(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * maps a (possible) zero <code>expr</code> to <code>True</code> and returns <code>False</code>
   * otherwise.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PossibleZeroQ((E + Pi)^2 - E^2 - Pi^2 - 2*E*Pi)
   * True
   *
   * &gt;&gt; PossibleZeroQ(Sqrt(x^2) - x)
   * False
   * </pre>
   */
  private static final class PossibleZeroQ extends AbstractCorePredicateEvaluator
      implements IPredicate, IEvaluatedArguments {
    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine, OptionArgs options) {
      IExpr assumptionExpr = OptionArgs.determineAssumptions(options.getOption(S.Assumptions));
      if (!assumptionExpr.isAST()) {
        return evalArg1Boole(arg1, engine);
      }
      // the test at sample points knows nothing of the assumptions: Sqrt(x^2)-x is 0 for x>0
      return IAssumptions.with(assumptionExpr, engine, () -> {
        final IAssumptions assumptions = engine.getAssumptions();
        return evalArg1Boole(assumptions == null ? arg1
            : AssumptionFunctions.refineAssumptions(arg1, assumptions, engine), engine);
      });
    }

    /**
     * The evaluated predicate <code>PossibleZeroQ(expr)</code> has the second opinion of
     * {@link CompareUtil#isZeroAsWritten}. {@link #evalArg1Boole(IExpr, EvalEngine)}, which the
     * tests inside of other functions call through <code>ofQ</code>, does without it: Simplify
     * asks for every product it visits.
     */
    @Override
    public IExpr evaluate(final IAST ast, final EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      IExpr result = evaluatePredicate(ast, arg1, engine);
      if (result.isFalse() && arg1.isAST() && !arg1.isList() && !arg1.isAssociation()
          && CompareUtil.isZeroAsWritten((IAST) arg1, Config.SPECIAL_FUNCTIONS_TOLERANCE,
              engine)) {
        return S.True;
      }
      return result;
    }

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      IExpr expr = arg1;
      if (expr.isNumber()) {
        // a number is zero only if it is: PossibleZeroQ(1.*^-20) is False
        return F.isExactZero(expr);
      }
      if (expr.isAST()) {
        return CompareUtil.isPossibleZeroQ((IAST) expr, false, Config.SPECIAL_FUNCTIONS_TOLERANCE,
            engine);
      }
      return false;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, //
          F.list(F.Rule(S.Assumptions, S.$Assumptions)));
    }
  }

  /**
   *
   *
   * <pre>
   * PrimeQ(n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>n</code> is a integer prime number.<br>
   *
   * </blockquote>
   *
   * <pre>
   * PrimeQ(n, GaussianIntegers -&gt; True)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>n</code> is a Gaussian prime number.<br>
   *
   * </blockquote>
   *
   * <p>
   * For very large numbers, <code>PrimeQ</code> uses <a href=
   * "https://en.wikipedia.org/wiki/Prime_number#Primality_testing_versus_primality_proving">probabilistic
   * prime testing</a>, so it might be wrong sometimes<br>
   * (a number might be composite even though <code>PrimeQ</code> says it is prime).
   *
   * <p>
   * See:
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Prime_number">Wikipedia - Prime number</a>
   * <li><a href="https://en.wikipedia.org/wiki/Gaussian_integer#Gaussian_primes">Wikipedia -
   * Gaussian primes</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; PrimeQ(2)
   * True
   * &gt;&gt; PrimeQ(-3)
   * True
   * &gt;&gt; PrimeQ(137)
   * True
   * &gt;&gt; PrimeQ(2 ^ 127 - 1)
   * True
   * &gt;&gt; PrimeQ(1)
   * False
   * &gt;&gt; PrimeQ(2 ^ 255 - 1)
   * False
   * </pre>
   *
   * <p>
   * All prime numbers between 1 and 100:
   *
   * <pre>
   * &gt;&gt; Select(Range(100), PrimeQ)
   *  = {2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37, 41, 43, 47, 53, 59, 61, 67, 71, 73, 79, 83, 89, 97}
   * </pre>
   *
   * <p>
   * 'PrimeQ' has attribute 'Listable':
   *
   * <pre>
   * &gt;&gt; PrimeQ(Range(20))
   *  = {False, True, True, False, True, False, True, False, False, False, True, False, True, False, False, False, True, False, True, False}
   * </pre>
   *
   * <p>
   * The Gaussian integer <code>2 == (1 + i)*(1 − i)</code> isn't a Gaussian prime number:
   *
   * <pre>
   * &gt;&gt; PrimeQ(2, GaussianIntegers-&gt;True)
   * False
   *
   * &gt;&gt; PrimeQ(5+2*I, GaussianIntegers-&gt;True)
   * True
   * </pre>
   */
  private static final class PrimeQ extends AbstractFunctionOptionEvaluator
      implements Predicate<IInteger>, IPredicate {
    /** {@inheritDoc} */
    @Override

    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      boolean gaussianIntegers = options[0].isTrue();
      IExpr arg1 = ast.arg1();
      if (arg1.isComplex() && !gaussianIntegers) {
        gaussianIntegers = true;
      }
      return F.booleSymbol(evalArg1Boole(arg1, engine, gaussianIntegers));
    }

    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      if (!arg1.isInteger()) {
        return false;
      }
      return ((IInteger) arg1).isProbablePrime();
    }

    /**
     * Eval <a href="https://en.wikipedia.org/wiki/Gaussian_integer#Gaussian_primes">Gaussian
     * primes</a> if option <code>GaussianIntegers->True</code> is set.
     */
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine, boolean gaussianIntegers) {
      if (!gaussianIntegers) {
        return evalArg1Boole(arg1, engine);
      }
      Optional<IInteger[]> reImParts = arg1.gaussianIntegers();
      if (reImParts.isEmpty()) {
        return false;
      }
      IInteger[] gaussian = reImParts.get();
      if (gaussian[1].isZero()) {
        if (gaussian[0].isProbablePrime()) {
          return gaussian[0].abs().mod(F.C4).equals(F.C3);
        }
        return false;
      }
      if (gaussian[0].isZero()) {
        if (gaussian[1].isProbablePrime()) {
          return gaussian[1].abs().mod(F.C4).equals(F.C3);
        }
        return false;
      }
      // re^2 + im^2 is probable prime?
      return gaussian[0].powerRational(2L).add(gaussian[1].powerRational(2L)).isProbablePrime();
    }

    @Override
    public boolean test(final IInteger obj) {
      return obj.isProbablePrime();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.LISTABLE);
      setOptions(newSymbol, S.GaussianIntegers, S.False);
    }

  }

  private static final class RealValuedNumberQ extends AbstractFunctionEvaluator
      implements IPredicate {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr arg1 = ast.arg1();
      if (arg1.isNumber()) {
        if (arg1.isComplex() || arg1.isComplexNumeric()) {
          return S.False;
        }
        return F.booleSymbol(arg1.isReal());
      }
      if (arg1.isOverflow() || arg1.isUnderflow()) {
        return S.True;
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class RealValuedNumericQ extends AbstractFunctionEvaluator
      implements IPredicate {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr arg1 = engine.evalN(ast.arg1());
      if (arg1.isNumber()) {
        if (arg1.isComplexNumeric() || arg1.isComplex()) {
          return S.False;
        }
        return F.booleSymbol(arg1.isReal());
      }
      if (arg1.isOverflow() || arg1.isUnderflow()) {
        return S.True;
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class SparseArrayQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      return isSquareMatrixQ(arg1);
    }

    private IExpr isSquareMatrixQ(IExpr expr) {
      return F.booleSymbol(expr.isSparseArray());
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class SpecialsFreeQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr a1 = ast.arg1();
        return specialsFreeQ(a1, engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * SquareMatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a square matrix.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SquareMatrixQ({{1, 3 + 4*I}, {3 - 4*I, 2}})
   * True
   *
   * &gt;&gt; SquareMatrixQ({{}})
   * False
   * </pre>
   */
  private static final class SquareMatrixQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      return isSquareMatrixQ(arg1);
    }

    private IExpr isSquareMatrixQ(IExpr expr) {
      return F.booleSymbol(isSquareMatrix(expr));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  /**
   *
   *
   * <pre>
   * SymmetricMatrixQ(m)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>m</code> is a symmetric matrix.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Symmetric_matrix">Wikipedia - Symmetric matrix</a>
   * </ul>
   */
  private static class SymmetricMatrixQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    /** The element which is expected at the mirrored position of <code>expr</code>. */
    protected IExpr mirrored(IExpr expr) {
      return expr;
    }

    /**
     * Compare two numbers, the inexact ones numerically: a conjugated or negated number may have
     * the part <code>-0.0</code>, which isn't the same object as <code>0.0</code>.
     */
    protected static boolean isSameNumber(IExpr number1, IExpr number2, EvalEngine engine) {
      return number1.equals(number2) || ((number1.isInexactNumber() || number2.isInexactNumber())
          && S.Equal.ofQ(engine, number1, number2));
    }

    /** The comparison of the elements without an option. */
    protected boolean compareElements(IExpr expr1, IExpr expr2, EvalEngine engine) {
      if (expr1.isNumber() && expr2.isNumber()) {
        return isSameNumber(expr1, expr2, engine);
      }
      return S.Equal.ofQ(engine, expr1, expr2);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      int[] dims = arg1.isMatrix();
      if (dims == null || dims[0] != dims[1]) {
        // no square matrix
        return S.False;
      }

      if (arg1.isAST()) {
        final IAST matrix = (IAST) arg1;
        for (int i = 1; i <= dims[0]; i++) {
          IAST row = matrix.getAST(i);
          // an element on the diagonal is its own mirrored element
          for (int j = i; j <= dims[1]; j++) {
            IExpr expr = row.get(j);
            IExpr symmetricExpr = matrix.getPart(j, i);
            if (!isMirrored(expr, symmetricExpr, options, engine)) {
              return S.False;
            }
          }
        }
        return S.True;
      } else {
        return F.booleSymbol(((SparseArrayExpr) arg1).forAllMirrored(
            (x, y) -> isMirrored(x, y, options, engine)));
      }
    }

    private boolean isMirrored(IExpr expr, IExpr symmetricExpr, MatrixQOptions options,
        EvalEngine engine) {
      if (expr == symmetricExpr && mirrored(expr) == expr) {
        // the diagonal of a symmetric matrix is arbitrary
        return true;
      }
      return options.isDefault() ? compareElements(expr, symmetricExpr, engine)
          : options.isSame(engine.evaluate(mirrored(expr)), symmetricExpr, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(1);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.defaults());
    }
  }

  /**
   *
   *
   * <pre>
   * SyntaxQ(str)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is <code>True</code> if the given <code>str</code> is a string which has the correct syntax.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SyntaxQ("Integrate(f(x),{x,0,10})")
   * True
   * </pre>
   */
  private static final class SyntaxQ extends AbstractCorePredicateEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      if (ast.isAST1() && !arg1.isString()) {
        // String expected at position `1` in `2`.
        return Errors.printPositionMessage(S.SyntaxQ, "string", F.unaryAST1(S.SyntaxQ, arg1), 1,
            engine);
      }
      return evaluatePredicate(ast, arg1, engine);
    }

    @Override
    public boolean evalArg1Boole(final IExpr arg1, EvalEngine engine) {
      return arg1.isString() ? ExprParser.isSyntax(arg1.toString(), engine) : false;
    }
  }

  private static class UnitaryMatrixQ extends AbstractFunctionEvaluator implements IPredicate {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      int[] dims = arg1.isMatrix();
      if (dims == null) {
        // no square matrix
        return S.False;
      }

      MatrixQOptions options = MatrixQOptions.read(ast, 2, engine);
      if (options == null) {
        return F.NIL;
      }
      int p = dims[0];
      int q = dims[1];
      final IAST matrix = (IAST) arg1.normal(false);
      if (!options.isDefault() || !options.isNormalized()) {
        IExpr id = engine.evaluate(p >= q ? LinearAlgebraUtil.dotTogether(engine,
            F.ConjugateTranspose(matrix), matrix)
            : LinearAlgebraUtil.dotTogether(engine, matrix, F.ConjugateTranspose(matrix)));
        return F.booleSymbol(options.isNormalized() ? options.isIdentity(id, Math.min(p, q), engine)
            : options.isDiagonal(id, Math.min(p, q), engine));
      }
      if (dims[0] >= dims[1]) {
        IExpr id = engine.evaluate(F.Simplify(LinearAlgebraUtil.dotTogether(engine,
            F.ConjugateTranspose(matrix), matrix)));
        dims = id.isMatrix();
        if (dims != null && dims[0] == q && dims[1] == q) {
          return identityMatrixQ(dims, id, roundingError(matrix), engine);
        }
      } else {
        if (dims[0] <= dims[1]) {
          IExpr id = LinearAlgebraUtil.dotTogether(engine, matrix, F.ConjugateTranspose(matrix));
          dims = id.isMatrix();
          if (dims != null && dims[0] == p && dims[1] == p) {
            return identityMatrixQ(dims, id, roundingError(matrix), engine);
          }
        }
      }
      return S.False;
    }

    private static IExpr identityMatrixQ(int[] dims, IExpr id, double tolerance,
        EvalEngine engine) {
      IAST identityMatrix = (IAST) id;
      for (int i = 1; i <= dims[0]; i++) {
        IAST row = (IAST) identityMatrix.get(i);
        for (int j = 1; j <= dims[1]; j++) {
          IExpr expr = i == j ? row.get(j).minus(F.C1) : row.get(j);
          boolean zero = expr.isInexactNumber() ? isZeroEntry(expr, tolerance, engine)
              : expr.isPossibleZero(true);
          if (!zero) {
            return S.False;
          }
        }
      }
      return S.True;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return matrixQArgSize(2);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, MatrixQOptions.orthogonalDefaults());
    }
  }

  private static class UpperTriangularMatrixQ extends LowerTriangularMatrixQ {

    @Override
    protected boolean isZeroPosition(int row, int column, int diagonal) {
      return (long) row + diagonal > column;
    }
  }

  /**
   *
   *
   * <pre>
   * ValueQ(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if and only if <code>expr</code> is defined.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; ValueQ(x)
   * False
   *
   * &gt;&gt; x=1;
   * &gt;&gt; ValueQ(x)
   * True
   *
   * &gt;&gt; ValueQ(True)
   * False
   * </pre>
   */
  private static final class ValueQ extends AbstractFunctionOptionEvaluator
      implements Predicate<IExpr>, IPredicate {

    /**
     * Returns <code>True</code> if the 1st argument is an atomic object; <code>False</code>
     * otherwise
     */
    @Override
    public IExpr evaluate(IAST ast, int argSize, IExpr[] options, EvalEngine engine,
        IAST originalAST) {
      if (options[0] != S.Automatic) {
        if (options[0].isString("SymbolDefinitionsPresent")) {
          if (ast.arg1().isSymbol()) {
            return F.booleSymbol(ast.arg1().isValue(ISymbol.SYMBOL_DEFINITION_PRESENT));
          }
          if (ast.arg1().isAST()) {
            IAST arg1AST = (IAST) ast.arg1();
            if (!arg1AST.isFree(x -> x.isSymbol() && x.isValue(ISymbol.SYMBOL_DEFINITION_PRESENT),
                true)) {
              return S.True;
            }
          }
          return S.False;
        } else if (options[0].isString("TrialEvaluation")) {
          IExpr arg1 = ast.arg1();
          if (arg1.isAST()) {
            // a value is whatever changes the expression
            return F.booleSymbol(!engine.evaluate(arg1).isSame(arg1));
          }
          return F.booleSymbol(arg1.isValue(ISymbol.TRIAL_EVALUATION));
        } else if (options[0].isString("OwnValuesPresent")) {
          if (ast.arg1().isSymbol()) {
            return F.booleSymbol(ast.arg1().isValue(ISymbol.OWN_VALUES_PRESENT));
          }
          if (ast.arg1().isAST()) {
            IAST arg1AST = (IAST) ast.arg1();
            if (!arg1AST.isFree(x -> x.isSymbol() && x.isValue(ISymbol.OWN_VALUES_PRESENT), true)) {
              return S.True;
            }
          }
          return S.False;
        } else {
          // Value of option `1` is not Automatic, SymbolDefinitionsPresent, OwnValuesPresent or
          // TrialEvaluation.
          return Errors.printOptionValue(S.ValueQ, "bdmtd", S.Method, options[0], engine);
        }
      }
      // don't eval first argument; symbol has attribute HoldAll
      return F.booleSymbol(test(ast.arg1()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    /** A system variable like <code>$Version</code> or an abbreviation like <code>Thick</code>. */
    private static boolean isSymbolWithBuiltInValue(IExpr symbol) {
      return symbol.isBuiltInSymbol() && (symbol == S.Thick || symbol == S.Thin
          || symbol == S.Dashed || symbol == S.Dotted || symbol == S.DotDashed
          || symbol.toString().startsWith("$"));
    }

    /**
     * A head whose expressions stand for themselves: a list, a held expression, a pattern object or
     * a symbol which is no function, like <code>Automatic(1)</code>.
     */
    private static boolean isInertHead(IBuiltInSymbol head) {
      switch (head.ordinal()) {
        case ID.List:
        case ID.Hold:
        case ID.HoldForm:
        case ID.HoldComplete:
        case ID.HoldPattern:
        case ID.Missing:
        case ID.Slot:
        case ID.SlotSequence:
        case ID.Pattern:
        case ID.Blank:
        case ID.BlankSequence:
        case ID.BlankNullSequence:
        case ID.PatternTest:
        case ID.PatternSequence:
        case ID.Condition:
        case ID.Alternatives:
        case ID.Repeated:
        case ID.RepeatedNull:
        case ID.Except:
        case ID.Optional:
        case ID.OptionsPattern:
        case ID.Verbatim:
        case ID.DirectedInfinity:
        case ID.Automatic:
        case ID.All:
        case ID.None:
        case ID.True:
        case ID.False:
        case ID.Null:
          return true;
        default:
          return false;
      }
    }

    @Override
    public boolean test(final IExpr expr) {
      if (expr.isSymbol()) {
        return expr.isValue(ISymbol.OWN_VALUES_PRESENT) || isSymbolWithBuiltInValue(expr);
      }
      if (expr.isAST() || expr.isAssociation()) {
        IAST arg1AST = (IAST) expr;
        if (arg1AST.head().isBuiltInSymbol() && !isInertHead((IBuiltInSymbol) arg1AST.head())) {
          return true;
        }
        if (!arg1AST.isFree(
            x -> x.isSymbol()
                && x.isValue(ISymbol.OWN_VALUES_PRESENT | ISymbol.SYMBOL_DEFINITION_PRESENT),
            true)) {
          return true;
        }
      }
      return false;
    }


    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
      setOptions(newSymbol, new IBuiltInSymbol[] {S.Method}, new IExpr[] {S.Automatic});
    }

  }

  /**
   *
   *
   * <pre>
   * VectorQ(v)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>v</code> is a list of elements which are not themselves
   * lists.
   *
   * </blockquote>
   *
   * <pre>
   * VectorQ(v, f)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>True</code> if <code>v</code> is a vector and <code>f(x)</code> returns <code>
   * True</code> for each element <code>x</code> of <code>v</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; VectorQ({a, b, c})
   * True
   * </pre>
   */
  private static final class VectorQ extends AbstractCoreFunctionEvaluator
      implements IPredicate, IEvaluatedArguments {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      // a QuantityArray is measured as the array it stands for, not as its two arguments
      final IExpr arg1 =
          QuantityFunctions.normalizeQuantityArray(engine.evaluate(ast.arg1()));
      int dim = arg1.isVector();
      if (dim == (-1)) {
        return S.False;
      }
      if (ast.isAST1()) {
        return S.True;
      }
      if (ast.isAST2()) {
        final IASTAppendable temp = elementTest(ast, engine);
        if (temp == null) {
          // TODO SparseArray
          return F.NIL;
        }
        if (arg1.isAST()) {
          return F.booleSymbol(allElementsTrue((IAST) arg1, temp, engine));
        } else {
          FieldVector<IExpr> vector = Convert.list2Vector(arg1);
          if (vector != null) {
            for (int i = 0; i < dim; i++) {
              IExpr expr = vector.getEntry(i);
              temp.set(1, expr);
              if (!engine.evalTrue(temp)) {
                return S.False;
              }
            }
            return S.True;
          }
        }
      }
      return S.False;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * The test <code>f(#1)</code> of the evaluated second argument <code>f</code> of
   * <code>ast</code>, or <code>null</code> if <code>f</code> is a <code>SparseArray</code>.
   */
  private static IASTAppendable elementTest(IAST ast, EvalEngine engine) {
    final IExpr arg2 = engine.evaluate(ast.arg2());
    if (arg2.isSparseArray()) {
      return null;
    }
    IASTAppendable test = F.ast(arg2);
    test.append(F.Slot1);
    return test;
  }

  /**
   * <code>true</code> if the <code>test</code> from {@link #elementTest(IAST, EvalEngine)} gives
   * <code>True</code> for every element of <code>list</code>.
   */
  private static boolean allElementsTrue(IAST list, IASTAppendable test, EvalEngine engine) {
    return list.forAll(x -> {
      test.set(1, x);
      return engine.evalTrue(test);
    });
  }

  public static boolean isSquareMatrix(IExpr expr) {
    int[] dims = expr.isMatrix();
    return dims != null && dims[0] == dims[1];
  }

  /**
   * Returns{@link S#True}, if <code>expr</code> is free of any special symbols
   * {@link S#Indeterminate} or {@link S#DirectedInfinity}.
   * 
   * @param expr
   * @param engine
   */
  public static IExpr specialsFreeQ(IExpr expr, EvalEngine engine) {
    final IExpr arg1 = expr.isAtomicConstant() ? expr : engine.evaluate(expr);
    return F.booleSymbol(arg1.isSpecialsFree());
  }

  public static void initialize() {
    Initializer.init();
  }

  private PredicateQ() {}
}
