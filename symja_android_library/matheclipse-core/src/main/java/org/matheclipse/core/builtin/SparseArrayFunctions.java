package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.util.Arrays;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SymbolicArrayUtil;
import org.matheclipse.core.eval.exception.ASTElementLimitExceeded;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.interfaces.ISymbol;

public class SparseArrayFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.ArrayRules.setEvaluator(new ArrayRules());
      S.SparseArray.setEvaluator(new SparseArray());
    }
  }

  /**
   *
   *
   * <pre>
   * <code>ArrayRules(sparse-array)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the array of rules which define the sparse array.
   *
   * </blockquote>
   *
   * <pre>
   * <code>ArrayRules(nestedLists)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * return the array of rules which define the nested lists.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; a = {{{0,0},{1,1}},{{0,1},{0,1}}}
   * {{{0,0},{1,1}},{{0,1},{0,1}}}
   *
   * &gt;&gt; ArrayRules(a)
   * {{1,2,1}-&gt;1,{1,2,2}-&gt;1,{2,1,2}-&gt;1,{2,2,2}-&gt;1,{_,_,_}-&gt;0}
   * </code>
   * </pre>
   *
   * <h3>Related terms</h3>
   *
   * <p>
   * <a href="SparseArray.md">SparseArray</a>
   */
  private static class ArrayRules extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr defaultValue = F.C0;
      if (ast.isAST2()) {
        defaultValue = ast.arg2();
      }
      if (arg1.isSparseArray()) {
        ISparseArray sparseArray = (ISparseArray) arg1;
        if (ast.isAST1()) {
          defaultValue = sparseArray.getDefaultValue();
        }
        return sparseArray.arrayRules(defaultValue);
      }
      if (arg1.isList()) {
        return SparseArrayExpr.arrayRules((IAST) arg1, defaultValue);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   *
   *
   * <pre>
   * <code>SparseArray(nestedList)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a sparse array from a <code>nestedList</code> structure.
   *
   * </blockquote>
   *
   * <pre>
   * <code>SparseArray(arrayRules, listOfIntegers, defaultValue)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a sparse array from <code>arrayRules</code> with dimension <code>listOfIntegers
   * </code> and undefined elements are having <code>defaultValue</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>SparseArray(Automatic, listOfIntegers, defaultValue, crsList)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * create a sparse array from the compressed-row-storage <code>crsList</code> with dimension
   * <code>listOfIntegers</code> and undefined elements are having <code>defaultValue</code>.
   *
   * </blockquote>
   *
   * <p>
   * See
   *
   * <ul>
   * <li><a href="http://netlib.org/utk/papers/templates/node91.html">Netlib - Compressed Row
   * Storage (CRS)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; SparseArray({{1, 1} -&gt; 1, {2, 2} -&gt; 2, {3, 3} -&gt; 3, {1, 3} -&gt; 4})
   * SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)
   *
   * &gt;&gt; SparseArray({{1, 1} -&gt; 1, {2, 2} -&gt; 2, {3, 3} -&gt; 3, {1, 3} -&gt; 4}, Automatic, 0)
   * SparseArray(Number of elements: 4 Dimensions: {3,3} Default value: 0)
   * </code>
   * </pre>
   */
  private static class SparseArray extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      final int argSize = ast.argSize(); //

      IExpr arg1 = ast.arg1();
      if (argSize == 1 && SymbolicArrayUtil.isSymbolicArrayHead(arg1)) {
        // SparseArray(SymbolicZerosArray({2,2})) and friends build the explicit array first
        IExpr explicitArray = SymbolicArrayFunctions.normalSymbolicArray((IAST) arg1);
        if (explicitArray.isList()) {
          return F.sparseArray((IAST) explicitArray, F.C0);
        }
        return F.NIL;
      }
      IExpr defaultValue = F.NIL;

      if (argSize >= 3) {
        defaultValue = ast.arg3();
      }

      int defaultDimension = -1;
      int[] dimension = null;

      if (argSize >= 2) {
        IExpr arg2 = ast.arg2();
        if (arg2 == S.Automatic) {
          // automatic detection enabled
        } else if (arg2.isList()) {
          // List of Java int numbers expected in `1`.
          dimension = Validate.checkListOfInts(ast, arg2, 0, Integer.MAX_VALUE, engine);
          if (dimension == null) {
            return F.NIL;
          }
          if (Arrays.stream(dimension).anyMatch(d -> d == 0)) {
            if (!arg1.isEmptyList()) {
              // no rule fits: List of Java int numbers expected in `1`.
              Validate.checkListOfInts(ast, arg2, 1, Integer.MAX_VALUE, engine);
              return F.NIL;
            }
            // an array without elements has nothing to store, only the nested lists in front of
            // the empty level
            long size = 1;
            for (int d : dimension) {
              if (d == 0) {
                break;
              }
              size *= d;
              if (size > Config.MAX_AST_SIZE) {
                ASTElementLimitExceeded.throwIt(size);
              }
            }
            return emptyArray(dimension, 0);
          }
        } else {
          defaultDimension = arg2.toMachineInt();
          if (defaultDimension < 0) {
            return F.NIL; //
          }
        }

        // Handle Compressed Row Storage (CRS) Input Form
        if (argSize == 4) {
          if (dimension != null && arg1 == S.Automatic) {
            if (ast.arg4().isList3()) {
              IAST list = (IAST) ast.arg4();
              int version = list.arg1().toMachineInt();

              if (version == 1 && list.arg2().isList2()) {
                IAST second = (IAST) list.arg2();
                int[] columnIndicesDimension = second.arg2().isMatrix(false);

                // an array which stores no element has no column index
                boolean noElement = second.arg2().isEmptyList() && list.arg3().isEmptyList();
                if (second.arg1().isList() && (columnIndicesDimension != null || noElement)) {
                  int[] rowPointers =
                      Validate.checkListOfInts(ast, second.arg1(), 0, Integer.MAX_VALUE, engine);
                  if (rowPointers == null) {
                    return F.NIL; //
                  }

                  IAST columnIndices = (IAST) second.arg2();
                  IExpr nonZeroValues = list.arg3() == S.Pattern ? F.$b() : list.arg3();
                  ISparseArray result = SparseArrayExpr.newInputForm(dimension, defaultValue,
                      rowPointers, columnIndices, nonZeroValues);
                  if (result != null) {
                    return result;
                  }
                }
              }
              return F.NIL; //
            }
          }
        }
      }

      ISparseArray result = null;

      if (dimension == null && defaultDimension > 0 && arg1.isListOfRules()
          && ((IAST) arg1).forAll(rule -> rule.first().isInteger())) {
        // SparseArray({-1 -> a}, n): a vector of the length n, so that a negative position can be
        // counted from its end
        dimension = new int[] {defaultDimension};
      }
      if (arg1.isListOfRules()) {
        if (arg1.argSize() < 1 && dimension == null) { //
          // The dimensions cannot be determined from the position `1`.
          return Errors.printMessage(ast.topHead(), "exdims", F.list(arg1), engine);
        }
        if (SparseArrayExpr.reportMisplacedRule((IAST) arg1, dimension, defaultDimension,
            engine)) {
          return F.NIL;
        }
        result =
            SparseArrayExpr.newArrayRules((IAST) arg1, dimension, defaultDimension, defaultValue);
      } else if (arg1.isList()) {
        if (arg1.argSize() < 1) { //
          // The dimensions cannot be determined from the position `1`.
          return Errors.printMessage(ast.topHead(), "exdims", F.list(arg1), engine);
        }
        result = SparseArrayExpr.newDenseList((IAST) arg1.normal(false), defaultValue);
      } else if (arg1.isSparseArray()) {
        SparseArrayExpr sparseArray = (SparseArrayExpr) arg1;
        result = sparseArray.resize(dimension, defaultValue);
      } else if (arg1.isRuleAST()) {
        if (SparseArrayExpr.reportMisplacedRule(F.list(arg1), dimension, defaultDimension,
            engine)) {
          return F.NIL;
        }
        result =
            SparseArrayExpr.newArrayRules(F.list(arg1), dimension, defaultDimension, defaultValue);
      }

      if (result != null) {
        return result;
      }

      // List expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "list", ast, 1, engine);
    }

    /**
     * The nested list with the dimensions <code>dimension[level..]</code>, one of which is
     * <code>0</code>.
     */
    private static IAST emptyArray(int[] dimension, int level) {
      int n = dimension[level];
      if (n == 0) {
        return F.CEmptyList;
      }
      IAST row = emptyArray(dimension, level + 1);
      return F.constantArray(row, n);
    }


    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "bndtr",
          F.stringx("There are insufficient positions available in the `1` to fit all the values "
              + "`2` so some of the values will be omitted in the specification `3`."));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_4;
    }

  }

  public static void initialize() {
    Initializer.init();
  }

  private SparseArrayFunctions() {}
}
