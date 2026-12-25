package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.basic.OperationSystem;
import org.matheclipse.core.convert.Convert;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.EvalHistory;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.exception.ExitException;
import org.matheclipse.core.eval.exception.ReturnException;
import org.matheclipse.core.eval.exception.Validate;
import org.matheclipse.core.eval.exception.ValidateException;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionOptionEvaluator;
import org.matheclipse.core.eval.interfaces.IEvaluatedArguments;
import org.matheclipse.core.eval.util.PureFunctions;
import org.matheclipse.core.eval.util.positions.FlattenPositions;
import org.matheclipse.core.eval.util.positions.MapPositions;
import org.matheclipse.core.expression.ASTSeriesData;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.generic.Comparators;
import org.matheclipse.core.generic.Functors;
import org.matheclipse.core.generic.PredicateSort;
import org.matheclipse.core.generic.Predicates;
import org.matheclipse.core.generic.Predicates.IsBinaryFalse;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.EvalFlags.Flag;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IPatternObject;
import org.matheclipse.core.interfaces.IASTDataset;
import org.matheclipse.core.interfaces.IASTMutable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMap;
import org.matheclipse.core.patternmatching.PatternMatcherAndEvaluator;
import org.matheclipse.core.visit.IndexedLevel;
import org.matheclipse.core.visit.VisitorLevelSpecification;
import org.matheclipse.external.fastutil.ints.IntList;

public class StructureFunctions {

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.Apply.setEvaluator(new Apply());
      S.MapApply.setEvaluator(new MapApply());
      S.ByteCount.setEvaluator(new ByteCount());
      S.Depth.setEvaluator(new Depth());
      S.Exit.setEvaluator(new QuitExit());
      S.Flatten.setEvaluator(new Flatten());
      S.FlattenAt.setEvaluator(new FlattenAt());
      S.Function.setEvaluator(new Function());
      S.Head.setEvaluator(new Head());
      S.LeafCount.setEvaluator(new LeafCount());
      S.Map.setEvaluator(new Map());
      S.MapAll.setEvaluator(new MapAll());
      S.MapAt.setEvaluator(new MapAt());
      S.ReplaceAt.setEvaluator(new ReplaceAt());
      S.MapIndexed.setEvaluator(new MapIndexed());
      S.MapThread.setEvaluator(new MapThread());
      S.NumericalOrder.setEvaluator(new NumericalOrder());
      S.NumericalSort.setEvaluator(new NumericalSort());
      S.Order.setEvaluator(new Order());
      S.OrderedQ.setEvaluator(new OrderedQ());
      S.Operate.setEvaluator(new Operate());
      S.Parallelize.setEvaluator(new Parallelize());
      S.ParallelMap.setEvaluator(new ParallelMap());
      S.ParallelSelect.setEvaluator(new ParallelSelect());
      S.PatternOrder.setEvaluator(new PatternOrder());
      S.Quit.setEvaluator(new QuitExit());
      S.ReverseSort.setEvaluator(new ReverseSort());
      S.Scan.setEvaluator(new Scan());
      S.Sort.setEvaluator(new Sort());
      S.SortBy.setEvaluator(new SortBy());
      S.ReverseSortBy.setEvaluator(new ReverseSortBy());
      S.Symbol.setEvaluator(new Symbol());
      S.SymbolName.setEvaluator(new SymbolName());
      S.Thread.setEvaluator(new Thread());
      S.Through.setEvaluator(new Through());

    }
  }

  /**
   *
   *
   * <pre>
   * Apply(f, expr)
   *
   * f @@ expr
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * replaces the head of <code>expr</code> with <code>f</code>.
   *
   * <pre>
   * Apply(f, expr, levelspec)
   * </pre>
   *
   * <p>
   * applies <code>f</code> on the parts specified by <code>levelspec</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; f @@ {1, 2, 3}
   * f(1, 2, 3)
   * &gt;&gt; Plus @@ {1, 2, 3}
   * 6
   * </pre>
   *
   * <p>
   * The head of $expr$ need not be 'List':
   *
   * <pre>
   * &gt;&gt; f @@ (a + b + c)
   * f(a, b, c)
   * </pre>
   *
   * <p>
   * Apply on level 1:
   *
   * <pre>
   * &gt;&gt; Apply(f, {a + b, g(c, d, e * f), 3}, {1})
   * {f(a, b), f(c, d, e*f), 3}
   * </pre>
   *
   * <p>
   * The default level is 0:
   *
   * <pre>
   * &gt;&gt; Apply(f, {a, b, c}, {0})
   * f(a, b, c)
   * </pre>
   *
   * <p>
   * Range of levels, including negative level (counting from bottom):
   *
   * <pre>
   * &gt;&gt; Apply(f, {{{{{a}}}}}, {2, -3})
   * {{f(f({a}))}}
   * </pre>
   *
   * <p>
   * Convert all operations to lists:
   *
   * <pre>
   * &gt;&gt; Apply(List, a + b * c ^ e * f(g), {0, Infinity})
   * {a,{b,{c,e},{g}}}
   * </pre>
   *
   * <p>
   * Level specification x + y is not of the form n, {n} or {m, n}.
   *
   * <pre>
   * &gt;&gt; Apply(f, {a, b, c}, x+y)
   * Apply(f, {a, b, c}, x + y)
   * </pre>
   */
  private static class Apply extends AbstractFunctionOptionEvaluator {
    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      return applyInternal(ast, argSize, option, engine);
    }

    public static @AllowNIL IExpr applyInternal(IAST ast, int argSize, IExpr[] option, EvalEngine engine) {
      if (argSize == 1) {
        // the operator form Apply[f] stays as it is until it is given its argument
        return F.NIL;
      }
      if (argSize < 2 || argSize > 4) {
        return Errors.printArgMessage(ast, ARGS_2_4, engine);
      }
      IAST evaledAST = ast;
      int lastIndex = argSize;
      boolean includeHeads = option[0].isTrue();

      IExpr arg1 = evaledAST.arg1();
      // Apply replaces the head of its argument, which a Dataset has no way to do: setAtCopy threw
      // and the evaluation aborted. Its rows are what a head can be applied to.
      IExpr arg2 = IASTDataset.normalizeDataset(evaledAST.arg2());
      // a pattern object has the parts of its FullForm, also at a level specification
      arg2 = IPatternObject.normalForm(arg2);
      if (arg2.isSparseArray()) {
        ISparseArray sparseArray = (ISparseArray) arg2;
        if (lastIndex == 3) {
          // a level specification reaches below the rows
          arg2 = sparseArray.normal(false);
        } else {
          // the parts at level 1 are the rows of a matrix (sparse arrays themselves) or the
          // elements of a vector
          int n = sparseArray.getDimension()[0];
          IASTAppendable result = F.ast(arg1, n);
          for (int i = 1; i <= n; i++) {
            result.append(sparseArray.get(i));
          }
          return result;
        }
      }
      IExpr level = F.C0;
      if (lastIndex == 3) {
        level = evaledAST.get(3);
      } else {
        if (arg2.isAST()) {
          return ((IAST) arg2).setAtCopy(0, arg1);
        }
      }
      return evalApply(arg1, arg2, level, lastIndex, includeHeads, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the second argument is the expression, also if it is the rule Heads->False
      return ast.argSize() == 2 && ast.head().isSymbol() ? ARGS_2_4 : ARGS_1_4_2;
    }

    public static @AllowNIL IExpr evalApply(IExpr f, IExpr expr, IExpr levelExpr, int lastIndex,
        boolean includeHeads, EvalEngine engine) {

      // a pattern object at the level has the parts of its FullForm
      java.util.function.Function<IExpr, IExpr> af = x -> {
        IExpr normal = IPatternObject.normalForm(x);
        return normal.isASTOrAssociation() ? ((IAST) normal).apply(f) : F.NIL;
      };
      try {
        VisitorLevelSpecification level = null;
        if (lastIndex == 3) {
          level = new VisitorLevelSpecification(af, levelExpr, includeHeads, engine);
        } else {
          level = new VisitorLevelSpecification(af, 0);
        }

        return apply(f, expr, level);
      } catch (final ValidateException ve) {
        // see level specification
        return Errors.printMessage(S.Apply, ve, engine);
      }
      // return F.NIL;
    }


    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }

  }

  private static final class MapApply extends Apply {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize >= 2) {
        IASTMutable applyFunction = ast.appendAtClone(3, F.CListC1);
        applyFunction.set(0, S.Apply);
        return super.evaluate(applyFunction, argSize + 1, option, engine, originalAST);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   * <code>ByteCount(expr)</code> - how much memory the expression takes.
   *
   * <p>
   * What "how much" means is the implementation's own business - so this is Symja's storage that is
   * counted: a reference per slot of every node, the object header each one carries, and the
   * digits, characters or bits its atoms hold. Subexpressions are counted wherever they appear
   * rather than once.
   *
   * <p>
   * The walk is iterative. A structural walk is not counted by <code>$RecursionLimit</code>, so a
   * deep expression would end a recursive one in a StackOverflowError rather than in a message.
   */
  private static class ByteCount extends AbstractCoreFunctionEvaluator
      implements IEvaluatedArguments {

    /** An object header and the class pointer every node pays before it holds anything. */
    private static final long OBJECT_HEADER = 16L;

    /** One reference, as a 64 bit JVM stores it. */
    private static final long REFERENCE = 8L;

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.ZZ(byteCount(engine.evaluate(ast.arg1())));
    }

    private static long byteCount(IExpr expr) {
      long total = 0L;
      ArrayDeque<IExpr> pending = new ArrayDeque<IExpr>();
      pending.push(expr);
      while (!pending.isEmpty()) {
        IExpr current = pending.pop();
        if (current.isASTOrAssociation()) {
          IAST ast = (IAST) current;
          // the head is slot zero and is counted with the rest
          total += OBJECT_HEADER + REFERENCE * ast.size();
          for (int i = 0; i < ast.size(); i++) {
            pending.push(ast.get(i));
          }
        } else {
          total += atomByteCount(current);
        }
      }
      return total;
    }

    private static long atomByteCount(IExpr atom) {
      if (atom instanceof IStringX) {
        // a Java string is two objects, and its characters are two bytes each
        return 2L * OBJECT_HEADER + REFERENCE + 2L * atom.toString().length();
      }
      if (atom instanceof IInteger) {
        BigInteger value = ((IInteger) atom).toBigNumerator();
        return OBJECT_HEADER + REFERENCE + Math.max(REFERENCE, (value.bitLength() + 7) / 8);
      }
      if (atom.isSymbol()) {
        return OBJECT_HEADER + 2L * REFERENCE;
      }
      return OBJECT_HEADER + REFERENCE;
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
   * Depth(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the depth of <code>expr</code>.
   *
   * </blockquote>
   *
   * <p>
   * The depth of an expression is defined as one plus the maximum number of <code>Part</code>
   * indices required to reach any part of <code>expr</code>, except for heads.
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Depth(x)
   * 1
   *
   * &gt;&gt; Depth(x + y)
   * 2
   *
   * &gt;&gt; Depth({{{{x}}}})
   * 5
   * </pre>
   *
   * <p>
   * Complex numbers are atomic, and hence have depth 1:
   *
   * <pre>
   * &gt;&gt; Depth(1 + 2*I)
   * 1
   * </pre>
   *
   * <p>
   * <code>Depth</code> ignores heads:
   *
   * <pre>
   * &gt;&gt; Depth(f(a, b)[c])
   * 2
   * </pre>
   */
  private static final class Depth extends AbstractCoreFunctionOptionEvaluator
      implements IEvaluatedArguments {

    @Override
    protected IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine) {
      final IExpr arg1 = engine.evaluate(ast.arg1());
      boolean includeHeads = option[0].isTrue();
      return F.ZZ(arg1.depth(includeHeads));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  /**
   *
   *
   * <pre>
   * Flatten(expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * flattens out nested lists in <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Flatten(expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * stops flattening at level <code>n</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Flatten(expr, n, h)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * flattens expressions with head <code>h</code> instead of 'List'.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Flatten({{a, b}, {c, {d}, e}, {f, {g, h}}})
   * {a, b, c, d, e, f, g, h}
   * &gt;&gt; Flatten({{a, b}, {c, {e}, e}, {f, {g, h}}}, 1)
   * {a, b, c, {e}, e, f, {g, h}}
   * &gt;&gt; Flatten(f(a, f(b, f(c, d)), e), Infinity, f)
   * f(a, b, c, d, e)
   * &gt;&gt; Flatten({{a, b}, {c, d}}, {{2}, {1}})
   * {{a, c}, {b, d}}
   * &gt;&gt; Flatten({{a, b}, {c, d}}, {{1, 2}})
   * {a, b, c, d}
   * </pre>
   *
   * <p>
   * Flatten also works in irregularly shaped arrays
   *
   * <pre>
   * &gt;&gt; Flatten({{1, 2, 3}, {4}, {6, 7}, {8, 9, 10}}, {{2}, {1}})
   * {{1, 4, 6, 8}, {2, 7, 9}, {3, 10}}
   *
   * &gt;&gt; Flatten({{{111, 112, 113}, {121, 122}}, {{211, 212}, {221, 222, 223}}}, {{3}, {1}, {2}})
   * {{{111, 121}, {211, 221}}, {{112, 122}, {212, 222}}, {{113}, {223}}}
   *
   * &gt;&gt; Flatten({{{1, 2, 3}, {4, 5}}, {{6, 7}, {8, 9,  10}}}, {{3}, {1}, {2}})
   * {{{1, 4}, {6, 8}}, {{2, 5}, {7, 9}}, {{3}, {10}}}
   *
   * &gt;&gt; Flatten({{{1, 2, 3}, {4, 5}}, {{6, 7}, {8, 9, 10}}}, {{2}, {1, 3}})
   * {{1, 2, 3, 6, 7}, {4, 5, 8, 9, 10}}
   *
   * &gt;&gt; Flatten({{1, 2}, {3,4}}, {1, 2})
   * {1, 2, 3, 4}
   * </pre>
   *
   * <p>
   * Levels to be flattened together in {{-1, 2}} should be lists of positive integers.
   *
   * <pre>
   * &gt;&gt; Flatten({{1, 2}, {3, 4}}, {{-1, 2}})
   * Flatten({{1, 2}, {3, 4}}, {{-1, 2}}, List)
   * </pre>
   *
   * <p>
   * Level 2 specified in {{1}, {2}} exceeds the levels, 1, which can be flattened together in {a,
   * b}.
   *
   * <pre>
   * &gt;&gt; Flatten({a, b}, {{1}, {2}})
   * Flatten({a, b}, {{1}, {2}}, List)
   * </pre>
   *
   * <p>
   * Check <code>n</code> completion
   *
   * <pre>
   * &gt;&gt; m = {{{1, 2}, {3}}, {{4}, {5, 6}}}
   * &gt;&gt; Flatten(m, {2})
   * {{{1, 2}, {4}}, {{3}, {5, 6}}}
   * &gt;&gt; Flatten(m, {{2}})
   * {{{1, 2}, {4}}, {{3}, {5, 6}}}
   * &gt;&gt; Flatten(m, {{2}, {1}})
   * {{{1, 2}, {4}}, {{3}, {5, 6}}}
   * &gt;&gt; Flatten(m, {{2}, {1}, {3}})
   * {{{1, 2}, {4}}, {{3}, {5, 6}}}
   * </pre>
   *
   * <p>
   * Level 4 specified in {{2}, {1}, {3}, {4}} exceeds the levels, 3, which can be flattened
   * together in {{{1, 2}, {3}}, {{4}, {5, 6}}}.
   *
   * <pre>
   * &gt;&gt; Flatten(m, {{2}, {1}, {3}, {4}})
   * Flatten({{{1, 2}, {3}}, {{4}, {5, 6}}}, {{2}, {1}, {3}, {4}}, List)
   * </pre>
   *
   * <pre>
   * &gt;&gt; m{{1, 2, 3}, {4, 5, 6}, {7, 8, 9}};
   * &gt;&gt; Flatten(m, {1})
   * {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}
   * &gt;&gt; Flatten(m, {2})
   * {{1, 4, 7}, {2, 5, 8}, {3, 6, 9}}
   * &gt;&gt; Flatten(m, {3})
   *  : Level 3 specified in {3} exceeds the levels, 2, which can be flattened together in {{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}.
   * Flatten({{1, 2, 3}, {4, 5, 6}, {7, 8, 9}}, {3}, List)
   * &gt;&gt; Flatten(m, {2, 1})
   * {1, 4, 7, 2, 5, 8, 3, 6, 9}
   * Reproduce strange head behaviour
   * &gt;&gt; Flatten({{1}, 2}, {1, 2})
   *  : Level 2 specified in {1, 2} exceeds the levels, 1, which can be flattened together in {{1}, 2}.
   * Flatten({{1}, 2}, {1, 2}, List)
   * &gt;&gt; Flatten(a(b(1, 2), b(3)), {1, 2}, b)     (* MMA BUG: {{1, 2}} not {1, 2}  *)
   *  : Level 1 specified in {1, 2} exceeds the levels, 0, which can be flattened together in a(b(1, 2), b(3)).
   * Flatten(a(b(1, 2), b(3)), {1, 2}, b)
   * &gt;&gt; Flatten({{1, 2}, {3, {4}}}, {{1, 2}})
   * {1, 2, 3, {4}}
   * &gt;&gt; Flatten({{1, 2}, {3, {4}}}, {{1, 2, 3}})
   *  : Level 3 specified in {{1, 2, 3}} exceeds the levels, 2, which can be flattened together in {{1, 2}, {3, {4}}}.
   * Flatten({{1, 2}, {3, {4}}}, {{1, 2, 3}}, List)
   * &gt;&gt; Flatten(p(1, p(2), p(3)))
   * p(1, 2, 3)
   * &gt;&gt; Flatten(p(1, p(2), p(3)), 2)
   * p(1, 2, 3)
   * </pre>
   */
  private static final class Flatten extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {

      IExpr arg1 = engine.evaluate(ast.arg1());
      if (arg1.isDataset()) {
        // a dataset is already flat - it is rows of named cells, not a nested list - and the
        // reference gives it straight back. Flattening the rows would strip the names off the
        // values and leave Dataset(1, 2, 3, ...), which is the shape this whole family had wrong.
        return arg1;
      }
      if (ast.isAST1()) {
        if (arg1.isSparseArray()) {
          ISparseArray sparseArray = (ISparseArray) arg1;
          return sparseArray.flatten();
        }
      }
      if (arg1 instanceof SparseArrayExpr && (ast.isAST2() || ast.arg3() == S.List)) {
        final SparseArrayExpr flattened =
            flattenSparse((SparseArrayExpr) arg1, engine.evaluate(ast.arg2()));
        if (flattened != null) {
          return flattened;
        }
      }
      arg1 = denseArrays(arg1);
      if (arg1.isAST()) {
        final IAST arg1AST = (IAST) arg1;

        if (ast.isAST1()) {
          IAST resultList = EvalAttributes.flattenDeep(arg1AST.topHead(), arg1AST);
          if (resultList.isPresent()) {
            return resultList;
          }
          return arg1AST;
        } else if (ast.isAST2()) {
          IExpr arg2 = engine.evaluate(ast.arg2());
          if (arg2.isList()) {
            return flattenIndexSpec(arg1AST, (IAST) arg2, arg1AST.topHead(), engine);
          }
          int level = Validate.checkIntLevelType(arg2);
          if (level > 0) {
            IASTAppendable resultList = F.ast(arg1AST.topHead(),
                EvalAttributes.flattenAlloc(arg1AST.topHead(), arg1AST, level));
            if (EvalAttributes.flatten(arg1AST.topHead(), arg1AST, resultList, 0, level)) {
              return resultList;
            }
          }
          return arg1AST;
        } else if (ast.isAST3() && ast.arg3().isSymbol()) {
          IExpr arg2 = engine.evaluate(ast.arg2());
          if (arg2.isList()) {
            return flattenIndexSpec(arg1AST, (IAST) arg2, (ISymbol) ast.arg3(), engine);
          }
          int level = Validate.checkIntLevelType(arg2);
          if (level > 0) {
            IASTAppendable resultList = F.ast(arg1AST.topHead(),
                EvalAttributes.flattenAlloc((ISymbol) ast.arg3(), arg1AST, level));
            if (EvalAttributes.flatten((ISymbol) ast.arg3(), arg1AST, resultList, 0, level)) {
              return resultList;
            }
          }
          return arg1AST;
        }
        return F.NIL;
      }
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }

    /**
     * Flatten the levels of a sparse array for a number of levels or groups of levels.
     *
     * @return <code>null</code> for an invalid specification or if the result is too large
     */
    private static SparseArrayExpr flattenSparse(SparseArrayExpr array, IExpr spec) {
      final int rank = array.getDimension().length;
      if (spec.isList()) {
        final int[][] groups = levelGroups((IAST) spec);
        final int maxLevel = groups == null ? 0 : maxLevel(groups);
        if (maxLevel == 0 || maxLevel > rank
            || Arrays.stream(groups).anyMatch(g -> g.length == 0)) {
          return null;
        }
        return array.flattenLevels(completeGroups(groups, maxLevel));
      }
      final int level = spec.isInfinity() ? rank : spec.toIntDefault();
      if (level <= 0) {
        return null;
      }
      return array.flattenLevels(
          new int[][] {java.util.stream.IntStream.rangeClosed(1, Math.min(level, rank - 1) + 1)
              .toArray()});
    }

    /** Replace the sparse arrays in the nested lists <code>expr</code> by lists. */
    private static IExpr denseArrays(IExpr expr) {
      if (expr.isSparseArray()) {
        return expr.normal(false);
      }
      if (expr.isList() && !expr.isFree(x -> x.isSparseArray(), false)) {
        return ((IAST) expr).map(StructureFunctions.Flatten::denseArrays);
      }
      return expr;
    }

    /**
     * Flatten with an index specification of the form
     * <code>{{s11,s12,...},{s21,s22,...},...}</code> (or the shorthand <code>{i,j,...}</code> which
     * is treated as a single group). Each new level <code>i</code> of the result is built by
     * combining all original levels listed in the <code>i</code>-th group. Original levels which
     * are not mentioned are appended as trailing single-level groups. Works for irregularly shaped
     * (ragged) arrays.
     *
     * @param list the (nested) expression which should be flattened
     * @param spec the non-empty index specification
     * @param head the head which identifies the sublists to descend into and the head of the result
     * @param engine the evaluation engine
     * @return the flattened expression or {@link F#NIL} if the specification is invalid
     */
    private static @AllowNIL IExpr flattenIndexSpec(IAST list, IAST spec, ISymbol head, EvalEngine engine) {
      final int[][] groups = levelGroups(spec);
      final int maxLevel = groups == null ? 0 : maxLevel(groups);
      if (maxLevel == 0) {
        return F.NIL;
      }

      int minDepth = minListDepth(list, head);
      if (maxLevel > minDepth) {
        int exceeding = maxLevel;
        for (int level = 1; level <= maxLevel; level++) {
          if (isMentioned(groups, level) && level > minDepth) {
            exceeding = level;
            break;
          }
        }
        // Level `1` specified in `2` exceeds the levels, `3`, which can be flattened together in
        // `4`.
        return Errors.printMessage(S.Flatten, "flrl",
            F.List(F.ZZ(exceeding), spec, F.ZZ(minDepth), list), engine);
      }

      final int[][] allGroups = completeGroups(groups, maxLevel);

      // enumerate all existing position tuples (of length maxLevel) with their leaf elements
      List<int[]> positions = new ArrayList<int[]>();
      List<IExpr> leaves = new ArrayList<IExpr>();
      collectPositions(list, head, 1, maxLevel, new int[maxLevel], positions, leaves);

      // the permutation of original levels induced by the (completed) grouping
      final int[] permutation = new int[maxLevel];
      int p = 0;
      for (int[] group : allGroups) {
        for (int level : group) {
          permutation[p++] = level;
        }
      }

      // sort the record indices lexicographically by the permuted position tuple
      Integer[] order = new Integer[positions.size()];
      for (int i = 0; i < order.length; i++) {
        order[i] = i;
      }
      Arrays.sort(order, (x, y) -> {
        int[] px = positions.get(x);
        int[] py = positions.get(y);
        for (int i = 0; i < permutation.length; i++) {
          int compare = Integer.compare(px[permutation[i] - 1], py[permutation[i] - 1]);
          if (compare != 0) {
            return compare;
          }
        }
        return 0;
      });

      int[] groupLengths = new int[allGroups.length];
      for (int i = 0; i < allGroups.length; i++) {
        groupLengths[i] = allGroups[i].length;
      }
      return buildNested(order, 0, order.length, positions, leaves, permutation, groupLengths, 0, 0,
          head);
    }

    /**
     * The groups of (positive integer) levels of a list of integers or a list of lists of integers.
     *
     * @return <code>null</code> if the specification is invalid or if a level is used twice
     */
    private static int[][] levelGroups(IAST spec) {
      final int[][] groups;
      if (spec.isEmpty()) {
        return null;
      } else if (spec.forAll(x -> x.isList())) {
        groups = new int[spec.argSize()][];
        for (int i = 1; i < spec.size(); i++) {
          groups[i - 1] = toLevelArray((IAST) spec.get(i));
          if (groups[i - 1] == null) {
            return null;
          }
        }
      } else {
        groups = new int[][] {toLevelArray(spec)};
        if (groups[0] == null) {
          return null;
        }
      }
      final int[] levels = Arrays.stream(groups).flatMapToInt(Arrays::stream).toArray();
      return Arrays.stream(levels).distinct().count() == levels.length ? groups : null;
    }

    /** The largest level of the groups or 0 if there is no level. */
    private static int maxLevel(int[][] groups) {
      return Arrays.stream(groups).flatMapToInt(Arrays::stream).max().orElse(0);
    }

    private static boolean isMentioned(int[][] groups, int level) {
      return Arrays.stream(groups).flatMapToInt(Arrays::stream).anyMatch(l -> l == level);
    }

    /** The groups followed by a group for each level up to maxLevel which isn't mentioned. */
    private static int[][] completeGroups(int[][] groups, int maxLevel) {
      final List<int[]> result = new ArrayList<int[]>(Arrays.asList(groups));
      for (int level = 1; level <= maxLevel; level++) {
        if (!isMentioned(groups, level)) {
          result.add(new int[] {level});
        }
      }
      return result.toArray(new int[0][]);
    }

    /**
     * Convert a list which is expected to contain positive integers into a Java <code>int[]</code>.
     *
     * @param list a list which is expected to contain positive integers only
     * @return the positive integers as an array or <code>null</code> if the list contains an
     *         invalid (non positive integer) element
     */
    private static int[] toLevelArray(IAST list) {
      int[] result = new int[list.argSize()];
      for (int i = 1; i < list.size(); i++) {
        int value = list.get(i).toMachineInt();
        if (F.isNotPresent(value) || value <= 0) {
          return null;
        }
        result[i - 1] = value;
      }
      return result;
    }

    /**
     * The number of nested <code>head</code>-headed levels which are present along <b>every</b>
     * path of <code>expr</code> (i.e. the depth of the shallowest leaf). This is the maximum level
     * number which can be flattened together.
     */
    private static int minListDepth(IExpr expr, ISymbol head) {
      if (!expr.isAST(head)) {
        return 0;
      }
      IAST ast = (IAST) expr;
      if (ast.argSize() == 0) {
        return 1;
      }
      int min = Integer.MAX_VALUE;
      for (int i = 1; i < ast.size(); i++) {
        int depth = minListDepth(ast.get(i), head);
        if (depth < min) {
          min = depth;
        }
      }
      return 1 + min;
    }

    /**
     * Recursively collect all existing position tuples of length <code>maxLevel</code> together
     * with the leaf element found at each position.
     */
    private static void collectPositions(IAST node, ISymbol head, int level, int maxLevel,
        int[] tuple, List<int[]> positions, List<IExpr> leaves) {
      for (int i = 1; i < node.size(); i++) {
        tuple[level - 1] = i;
        IExpr element = node.get(i);
        if (level == maxLevel) {
          positions.add(tuple.clone());
          leaves.add(element);
        } else if (element.isAST(head)) {
          collectPositions((IAST) element, head, level + 1, maxLevel, tuple, positions, leaves);
        }
      }
    }

    /**
     * Build the nested result from the sorted records by grouping them level by level. Within the
     * range <code>[from, to)</code> the records share the same key prefix for the groups before
     * <code>groupIndex</code>.
     */
    private static IAST buildNested(Integer[] order, int from, int to, List<int[]> positions,
        List<IExpr> leaves, int[] permutation, int[] groupLengths, int groupIndex, int keyStart,
        ISymbol head) {
      if (groupIndex == groupLengths.length - 1) {
        IASTAppendable result = F.ast(head, to - from);
        // innermost level: every record contributes one leaf element
        for (int i = from; i < to; i++) {
          result.append(leaves.get(order[i]));
        }
        return result;
      }
      int length = groupLengths[groupIndex];
      int groups = from < to ? 1 : 0;
      for (int k = from + 1; k < to; k++) {
        if (!sameKey(positions.get(order[k - 1]), positions.get(order[k]), permutation, keyStart,
            length)) {
          groups++;
        }
      }
      IASTAppendable result = F.ast(head, groups);
      int i = from;
      while (i < to) {
        int j = i + 1;
        while (j < to && sameKey(positions.get(order[i]), positions.get(order[j]), permutation,
            keyStart, length)) {
          j++;
        }
        result.append(buildNested(order, i, j, positions, leaves, permutation, groupLengths,
            groupIndex + 1, keyStart + length, head));
        i = j;
      }
      return result;
    }

    /**
     * Compare two position tuples on the levels which belong to a single group (the
     * <code>length</code> permutation entries starting at <code>keyStart</code>).
     */
    private static boolean sameKey(int[] a, int[] b, int[] permutation, int keyStart, int length) {
      for (int i = keyStart; i < keyStart + length; i++) {
        int level = permutation[i] - 1;
        if (a[level] != b[level]) {
          return false;
        }
      }
      return true;
    }
  }

  /**
   *
   *
   * <pre>
   * FlattenAt(expr, position)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * flattens out nested lists at the given <code>position</code> in <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; FlattenAt(f(a, g(b,c), {d, e}, {f}), -2)
   * f(a,g(b,c),d,e,{f})
   *
   * &gt;&gt; FlattenAt(f(a, g(b,c), {d, e}, {f}), 4)
   * f(a,g(b,c),{d,e},f)
   * </pre>
   */
  private static final class FlattenAt extends AbstractCoreFunctionEvaluator {

    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      IExpr arg1 = engine.evaluate(ast.arg1());
      IExpr arg2 = engine.evaluate(ast.arg2());

      if (arg1.isAST()) {
        IAST ast1 = (IAST) arg1;
        return ListFunctions.applyAtPositions(ast, ast1, arg2, false, true,
            positions -> FlattenPositions.flattenListOfPositions(ast1, positions),
            position -> FlattenPositions.flattenPositions(ast1, position), engine);
      }
      // Part `1` of `2` does not exist.
      return Errors.printMessage(ast.topHead(), "partw", F.list(arg2, arg1), engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }

    @Override
    public void setUp(ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  private static final class Function extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() == S.Function) {
        // the Function(...) itself, not an application of it
        if (!PureFunctions.validate(ast, engine)) {
          return F.NIL;
        }
        IExpr temp = engine.evalHoldPattern(ast, true, false);
        return (temp.isPresent() && !temp.equals(ast)) ? temp : F.NIL;
      }

      if (ast.head().isAST()) {
        final IAST function = (IAST) ast.head();
        if (!PureFunctions.validate(function, engine)) {
          return F.NIL;
        }
        final int attributes = PureFunctions.attributes(function, engine);
        IAST astEvaled = engine.evalArgs(ast, attributes, false).orElse(ast);
        if (!Attribute.SEQUENCEHOLD.isSetIn(attributes)) {
          // Sequence @@ {2, 3} is a Sequence only now: it fills the parameters like written ones
          astEvaled = F.flattenSequence(astEvaled).orElse(astEvaled);
        }
        if (astEvaled.hasSpecialArg() && astEvaled.exists(x -> x.isAST(S.Unevaluated, 2))) {
          // an argument in Unevaluated is passed as it is, without the wrapper
          astEvaled = astEvaled.map(x -> x.isAST(S.Unevaluated, 2) ? x.first() : x);
        }

        if (Attribute.LISTABLE.isSetIn(attributes)) {
          // Listable threads the *application* over list arguments, before they are substituted
          // into the body. Threading the already substituted body instead would thread the wrong
          // expression as soon as the body holds its arguments, e.g. Piecewise(...): there the
          // list ends up inside the branch condition.
          IExpr threaded = engine.threadASTListArgs(astEvaled, S.Function, "tdlen");
          if (threaded.isPresent()) {
            return engine.evaluate(threaded);
          }
        }

        if (function.isAST1()) {
          return PureFunctions.applySlotForm(function, astEvaled, engine);
        }
        if (function.arg1() == S.Null) {
          // Function(Null, body) names no parameters - the body reads its arguments as slots. It
          // is how a function with attributes is written without binding a symbol, and WLJS writes
          // its kernel-abort callback that way
          return PureFunctions.applySlotForm(function.arg2(), function, astEvaled, engine);
        }
        if (function.isAST2() || function.isAST3()) {
          return PureFunctions.applyNamedForm(function, astEvaled, attributes, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set HOLDALL - the arguments are evaluated before applying the 'function
      // head'
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }

  /**
   *
   *
   * <pre>
   * <code>Head(expr)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the head of the expression or atom <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * <code>Head(expr, newHead)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns <code>newHead(Head(expr))</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; Head(a * b)
   * Times
   *
   * &gt;&gt; Head(6)
   * Integer
   *
   * &gt;&gt; Head(6+I)
   * Complex
   *
   * &gt;&gt; Head(6.0)
   * Real
   *
   * &gt;&gt; Head(6.0+I)
   * Complex
   *
   * &gt;&gt; Head(3/4)
   * Rational
   *
   * &gt;&gt; Head(x)
   * Symbol
   * </code>
   * </pre>
   */
  private static class Head extends AbstractCoreFunctionEvaluator implements IEvaluatedArguments {
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      // if (arg1.hasFlag(Flag.BUILT_IN_EVALED)) {
      // IExpr head = arg1.head();
      // if (ast.isAST2()) {
      // return F.unaryAST1(engine.evaluate(ast.arg2()), head);
      // }
      // return head;
      // }
      IExpr head = engine.evaluate(arg1).head();
      if (ast.isAST2()) {
        return F.unaryAST1(engine.evaluate(ast.arg2()), head);
      }
      return head;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** Count the number of leaves of an expression. */
  public static class LeafCount extends AbstractCoreFunctionOptionEvaluator
      implements IEvaluatedArguments {

    @Override
    protected @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] options,
        final EvalEngine engine) {
      IExpr expr = engine.evaluate(ast.arg1());
      if (options[0].isFalse()) {
        return F.ZZ(leavesWithoutHeads(expr));
      }
      return options[0].isTrue() ? F.ZZ(leafCount(expr)) : F.NIL;
    }

    /**
     * The leaves of <code>Heads -&gt; False</code>: the heads of the expression and of its parts
     * and everything in those heads are left out.
     */
    private static long leavesWithoutHeads(IExpr expr) {
      long count = 0L;
      // the last argument is followed in the loop: a chain f(f(f(...))) needs no Java frame per
      // level
      while (true) {
        if (expr instanceof IPatternObject) {
          expr = ((IPatternObject) expr).toFullFormAST();
          continue;
        }
        if (expr.isAST()) {
          IAST list = (IAST) expr;
          final int last = list.size() - 1;
          if (last < 1) {
            return count;
          }
          for (int i = 1; i < last; i++) {
            count += leavesWithoutHeads(list.get(i));
          }
          expr = list.get(last);
          continue;
        }
        // a fraction or a complex number counts its two parts and its head
        return count + (expr.isAtom() && expr.leafCount() > 1L ? expr.leafCount() - 1L : 1L);
      }
    }

    /**
     * The leaves of an expression, with a pattern counted as the expression it is written as:
     * <code>x_</code> is <code>Pattern(x, Blank())</code> and has 3.
     */
    private static long leafCount(IExpr expr) {
      long count = 0L;
      while (true) {
        if (expr instanceof IPatternObject) {
          expr = ((IPatternObject) expr).toFullFormAST();
          continue;
        }
        if (expr.isAST()) {
          IAST list = (IAST) expr;
          final int last = list.size() - 1;
          for (int i = 0; i < last; i++) {
            count += leafCount(list.get(i));
          }
          expr = list.get(last);
          continue;
        }
        return count + expr.leafCount();
      }
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.True);
    }
  }

  /**
   *
   *
   * <pre>
   * Map(f, expr)  or  f /@ expr
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> to each part on the first level of <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Map(f, expr, levelspec)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies f to each level specified by <code>levelspec</code> of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; f /@ {1, 2, 3}
   * {f(1),f(2),f(3)}
   * &gt;&gt; #^2&amp; /@ {1, 2, 3, 4}
   * {1,4,9,16}
   * </pre>
   *
   * <p>
   * Map <code>f</code> on the second level:
   *
   * <pre>
   * &gt;&gt; Map(f, {{a, b}, {c, d, e}}, {2})
   * {{f(a),f(b)},{f(c),f(d),f(e)}}
   * </pre>
   *
   * <p>
   * Include heads:
   *
   * <pre>
   * &gt;&gt; Map(f, a + b + c, Heads-&gt;True)
   * f(Plus)[f(a),f(b),f(c)]
   * </pre>
   *
   * <p>
   * Level specification a + b is not of the form n, {n} or {m, n}.
   *
   * <pre>
   * &gt;&gt; Map(f, expr, a+b, Heads-&gt;True)
   * Map(f, expr, a + b, Heads -&gt; True)
   * </pre>
   */
  private static class Map extends AbstractFunctionOptionEvaluator {

    @Override
    public int emptyOptionListPosition() {
      // no level specification is an empty list
      return 3;
    }
    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      boolean includeHeads = option[0].isTrue();
      IExpr arg1 = ast.arg1();
      // a Dataset walks as rows, not as a structure - see IASTDataset#normalizeDataset; a pattern
      // object has the parts of its FullForm
      IExpr arg2 = IPatternObject.normalForm(IASTDataset.normalizeDataset(ast.arg2()));
      if (arg2.isNumericArray()) {
        // The function `1` does not currently support traversal of NumericArray objects.
        return Errors.printMessage(S.Map, "bnadis", F.list(S.Map), engine);
      }
      if (arg2.isSparseArray() && !includeHeads) {
        ISparseArray sparse = (ISparseArray) arg2;
        int rank = sparse.getDimension().length;
        if (argSize == 2) {
          if (rank == 1) {
            return sparse.map(x -> F.unaryAST1(arg1, x));
          }
          // the parts of a sparse array of a higher rank are its rows
          return sparse.parts().map(x -> F.unaryAST1(arg1, x));
        }
        IExpr levelSpec = ast.get(argSize);
        if (levelSpec.isList1()) {
          int level = levelSpec.first().toIntDefault();
          if (level == rank) {
            // the level of the elements keeps the sparse structure
            return sparse.map(x -> F.unaryAST1(arg1, x));
          }
          if (level == 1) {
            return sparse.parts().map(x -> F.unaryAST1(arg1, x));
          }
        }
      }
      VisitorLevelSpecification level;
      if (argSize == 3) {
        level = new VisitorLevelSpecification(x -> F.unaryAST1(arg1, x), ast.get(argSize),
            includeHeads, engine);
      } else {
        level = new VisitorLevelSpecification(x -> F.unaryAST1(arg1, x), 1, includeHeads);
      }
      if (arg2.isSparseArray()) {
        // a level below the top is a level of the dense array
        IExpr dense = arg2.normal(false);
        return dense.accept(level).orElse(dense);
      }
      return arg2.accept(level).orElse(arg2);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  private static class MapAll extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      final IExpr arg1 = ast.arg1();
      final VisitorLevelSpecification level = new VisitorLevelSpecification(
          x -> F.unaryAST1(arg1, x), 0, Integer.MAX_VALUE, option[0].isTrue());

      final IExpr result = ast.arg2().accept(level);
      return result.isPresent() ? result : ast.arg2();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }

  private static class MapAt extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        if (ast.head().isAST2() && ast.isAST1()) {
          // use operator form: MapAt(f, 3)[{a, b, c, d}] -> {a,b,f(c),d}
          IAST headAST = (IAST) ast.head();
          ast = F.ternaryAST3(S.MapAt, headAST.arg1(), ast.arg1(), headAST.arg2());
        } else {
          return F.NIL;
        }
      }

      if (ast.isAST3()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isSparseArray()) {
          // the result is a list; a position with fewer levels than the array has selects a sparse
          // array
          final IExpr spec = ast.arg3();
          int level = spec.isList() ? spec.argSize() : 1;
          if (spec.isListOfLists()) {
            level = 1;
            for (IExpr position : (IAST) spec) {
              level = Math.max(level, position.argSize());
            }
          }
          arg2 = arg2 instanceof SparseArrayExpr ? ((SparseArrayExpr) arg2).nestedParts(level)
              : arg2.normal(false);
        }
        if (arg2.isAssociation()) {
          final int position = ast.arg3().toIntDefault();
          if (position == 0 || position == -arg2.size()) {
            // the head
            return ((IAssociation) arg2).values().apply(F.unaryAST1(ast.arg1(), S.Association));
          }
        }
        if (arg2.isASTOrAssociation()) {
          try {
            final IAST ast2 = (IAST) arg2;
            final IExpr arg1 = ast.arg1();
            java.util.function.Function<IExpr, IExpr> function = x -> F.unaryAST1(arg1, x);
            // CPD-OFF MapAt and ReplaceAt name their own builtin in messages
            IExpr result = applyAtPositions(function, ast2, ast.arg3());
            if (result != null) {
              return result;
            }
          } catch (final ValidateException ve) {
            return Errors.printMessage(ast.topHead(), ve, engine);
          } catch (RuntimeException rex) {
            if (Config.DEBUG) {
              rex.printStackTrace();
            }
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.MapAt, rex, engine);
            // CPD-ON
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_0;
    }
  }

  /**
   * Apply <code>function</code> at the given positions of <code>expr</code>. A single integer,
   * string, key, <code>All</code> or <code>Span</code> is a position by itself.
   *
   * @param function the function which should be applied at the positions
   * @param expr the expression
   * @param positions a position, a list of position parts or a list of positions
   * @return <code>null</code> if <code>positions</code> is not a list after normalisation
   */
  private static IExpr applyAtPositions(java.util.function.Function<IExpr, IExpr> function,
      IAST expr, IExpr positions) {
    if (positions.isInteger() || positions.isString() || positions.isKey() || positions == S.All
        || positions.isAST(S.Span, 3, 4)) {
      positions = F.list(positions);
    }
    if (positions.isListOfLists()) {
      return MapPositions.mapListOfPositions(function, expr, (IAST) positions);
    } else if (positions.isList()) {
      IExpr temp = MapPositions.mapPositions(function, expr, (IAST) positions);
      if (temp.isPresent()) {
        return temp;
      }
      return expr;
    }
    return null;
  }

  private static class ReplaceAt extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        if (ast.head().isAST2() && ast.isAST1()) {
          // use operator form:
          IAST headAST = (IAST) ast.head();
          ast = F.ternaryAST3(S.ReplaceAt, ast.arg1(), headAST.arg1(), headAST.arg2());
        } else {
          return F.NIL;
        }
      }

      if (ast.isAST3()) {
        IExpr arg1 = ast.arg1();
        if (arg1.isSparseArray()) {
          arg1 = arg1.normal(false);
        }
        if (arg1.isASTOrAssociation()) {
          try {
            final IAST ast1 = (IAST) arg1;
            final IExpr arg2 = ast.arg2();
            java.util.function.Function<IExpr, IExpr> rules = Functors.wholeRules(arg2, engine);
            // a part which no rule matches stays unchanged
            java.util.function.Function<IExpr, IExpr> function = x -> rules.apply(x).orElse(x);
            // CPD-OFF MapAt and ReplaceAt name their own builtin in messages
            IExpr result = applyAtPositions(function, ast1, ast.arg3());
            if (result != null) {
              return result;
            }
          } catch (final ValidateException ve) {
            return Errors.printMessage(ast.topHead(), ve, engine);
          } catch (RuntimeException rex) {
            if (Config.DEBUG) {
              rex.printStackTrace();
            }
            Errors.rethrowsInterruptException(rex);
            return Errors.printMessage(S.ReplaceAt, rex, engine);
            // CPD-ON
          }
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_0;
    }
  }


  /**
   *
   *
   * <pre>
   * MapIndexed(f, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> to each part on the first level of <code>expr</code> and appending the
   * elements position as a list in the second argument.
   *
   * </blockquote>
   *
   * <pre>
   * MapIndexed(f, expr, levelspec)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> to each level specified by <code>levelspec</code> of <code>expr
   * </code> and appending the elements position as a list in the second argument.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MapIndexed(f, {{{{a, b}, {c, d}}}, {{{u, v}, {s, t}}}}, 2)
   * {f({f({{a,b},{c,d}},{1,1})},{1}),f({f({{u,v},{s,t}},{2,1})},{2})}
   * </pre>
   */
  private static final class MapIndexed extends AbstractFunctionOptionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {

      boolean includeHeads = option[0].isTrue();
      IExpr arg1 = ast.arg1();
      IndexedLevel level;
      if (argSize == 3) {
        level = new IndexedLevel((x, y) -> F.binaryAST2(arg1, x, y), ast.get(argSize), includeHeads,
            engine);
      } else {
        level = new IndexedLevel((x, y) -> F.binaryAST2(arg1, x, y), 1, includeHeads);
      }

      IExpr arg2 = ast.arg2();
      if (arg2.isSparseArray()) {
        arg2 = argSize == 2 ? ((ISparseArray) arg2).parts() : arg2.normal(false);
      }
      // as for a sparse array: the level visitor walks the rows, not the dataset object, which it
      // used to read as a structure and map over into nonsense
      arg2 = IASTDataset.normalizeDataset(arg2);
      // if (arg2.isAssociation()) {
      // // `1` currently not supported in `2`.
      // return Errors.printMessage(ast.topHead(), "unsupported",
      // F.List(S.Association, S.MapIndexed), engine);
      // }
      if (arg2.isASTOrAssociation()) {
        return level.visitAST(((IAST) arg2), new IExpr[0]).orElse(arg2);
      }
      return arg2;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }


  /**
   *
   *
   * <pre>
   * MapThread(`f`, {{`a1`, `a2`, ...}, {`b1`, `b2`, ...}, ...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns '{<code>f</code>(<code>a1</code>, <code>b1</code>, &hellip;), <code>f</code>(<code>
   * a2</code>, <code>b2</code>, &hellip;), &hellip;}'.<br>
   *
   * </blockquote>
   *
   * <pre>
   * MapThread(`f`, {`expr1`, `expr2`, ...}, `n`)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> at level <code>n</code>.<br>
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; MapThread(f, {{a, b, c}, {1, 2, 3}})
   * {f(a,1),f(b,2),f(c,3)}
   *
   * &gt;&gt; MapThread(f, {{{a, b}, {c, d}}, {{e, f}, {g, h}}}, 2)
   * {{f(a, e), f(b, f)}, {f(c, g), f(d, h)}}
   * </pre>
   *
   * <p>
   * Non-negative machine-sized integer expected at position 3 in MapThread(f, {{a, b}, {c, d}},
   * {1}).<br>
   *
   * <pre>
   * &gt;&gt; MapThread(f, {{a, b}, {c, d}}, {1})
   * MapThread(f, {{a, b}, {c, d}}, {1})
   * </pre>
   *
   * <p>
   * Object {a, b} at position {2, 1} in MapThread(f, {{a, b}, {c, d}}, 2) has only 1 of required 2
   * dimensions.<br>
   *
   * <pre>
   * &gt;&gt; MapThread(f, {{a, b}, {c, d}}, 2)
   * MapThread(f, {{a, b}, {c, d}}, 2)
   * </pre>
   *
   * <p>
   * Incompatible dimensions of objects at positions {2, 1} and {2, 2} of MapThread(f, {{a}, {b,
   * c}}); dimensions are 1 and 2.<br>
   *
   * <pre>
   * &gt;&gt; MapThread(f, {{a}, {b, c}})
   * MapThread(f, {{a}, {b, c}})
   *
   * &gt;&gt; MapThread(f, {})
   * {}
   *
   * &gt;&gt; MapThread(f, {a, b}, 0)
   * f(a, b)
   * </pre>
   *
   * <p>
   * Object a at position {2, 1} in MapThread(f, {a, b}, 1) has only 0 of required 1 dimensions.
   *
   * <pre>
   * &gt;&gt; MapThread(f, {a, b}, 1)
   * MapThread(f, {a, b}, 1)
   * </pre>
   */
  private static final class MapThread extends AbstractFunctionEvaluator {

    private static class MapThreadLevel {
      /** The permutation of the result tensor */
      final int level;

      final IExpr constant;

      private MapThreadLevel(IExpr constant, int level) {
        this.constant = constant;
        this.level = level;
      }

      private IAST mapThreadRecursive(final int recursionLevel, IAST lst,
          IASTAppendable resultList) {
        if (recursionLevel >= level) {
          return lst;
        }
        int size = lst.first().size() - 1;
        IAST list;
        if (level == recursionLevel + 1) {
          list = EvalAttributes.threadList(lst, S.List, constant, size);
          if (resultList != null) {
            resultList.append(list);
          }
        } else {
          list = EvalAttributes.threadList(lst, S.List, S.List, size);
          IASTAppendable result = F.ListAlloc(size);
          list.forEach(x -> mapThreadRecursive(recursionLevel + 1, (IAST) x, result));
          if (resultList != null) {
            resultList.append(result);
          }
          return result;
        }
        return list;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.arg2().isAST()) {
        int level = 1;
        if (ast.isAST3()) {
          level = ast.arg3().toIntDefault(-1);
          if (level < 0) {
            return F.NIL;
          }
        }

        IAST tensor = (IAST) ast.arg2();
        IntList dims = LinearAlgebraUtil.dimensions(tensor, tensor.head());
        if (dims.size() > level) {
          if (level == 0) {
            return tensor.apply(ast.arg1());
          }
          return new MapThreadLevel(ast.arg1(), level).mapThreadRecursive(0, tensor, null);
        }
        if (tensor.isEmptyList()) {
          return tensor;
        }
        // Object `1` at position {2,`2`} in `3` has only `4` of required `5` dimensions.
        return Errors.printMessage(S.MapThread, "mptd",
            F.List(tensor, F.C1, ast, F.ZZ(dims.size() - 1), F.ZZ(level)), engine);
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3_2;
    }
  }


  /**
   *
   *
   * <pre>
   * Order(a, b)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is <code>0</code> if <code>a</code> equals <code>b</code>. Is <code>-1</code> or <code>1
   * </code> according to canonical order of <code>a</code> and <code>b</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Order(3,4)
   * 1
   *
   * &gt;&gt; Order(4,3)
   * -1
   * </pre>
   */
  private static class Order extends AbstractFunctionEvaluator {

    /**
     * Compares the first expression with the second expression for order. Returns 1, 0, -1 as this
     * expression is canonical less than, equal to, or greater than the specified expression. <br>
     * <br>
     * (<b>Implementation note</b>: see the different results in the <code>IExpr#compareTo(IExpr)
     * </code> method)
     *
     * @see org.matheclipse.core.interfaces.IExpr#compareTo(IExpr)
     */
    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.ZZ(compareTo(ast.arg1(), ast.arg2()));
    }

    public int compareTo(final IExpr arg1, final IExpr arg2) {
      final int cp = arg1.compareTo(arg2);
      if (cp < 0) {
        return 1;
      } else if (cp > 0) {
        return -1;
      }
      return 0;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }


  private static final class NumericalOrder extends Order {

    @Override
    public int compareTo(final IExpr arg1, final IExpr arg2) {
      // canonical order
      final int cp = arg1.compareToNumerical(arg2);
      if (cp < 0) {
        return 1;
      } else if (cp > 0) {
        return -1;
      }
      return 0;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }


  private static class NumericalSort extends Sort {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      IsBinaryFalse isBinaryFalse = new Predicates.IsBinaryFalse(S.NumericalOrder);
      return sortByComparator(isBinaryFalse, ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

  }


  /**
   *
   *
   * <pre>
   * OrderedQ({a, b})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is <code>True</code> if <code>a</code> sorts before <code>b</code> according to canonical
   * ordering.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; OrderedQ({a, b})
   * True
   *
   * &gt;&gt; OrderedQ({b, a})
   * False
   * </pre>
   */
  private static final class OrderedQ extends AbstractFunctionEvaluator implements Predicate<IAST> {
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IAST arg1AST = Validate.checkASTOrAssociationType(ast, ast.arg1(), 1, engine);
      if (arg1AST.isPresent()) {
        if (arg1AST.isEmpty()) {
          return S.True;
        }
        if (ast.isAST2()) {
          return F.booleSymbol(test(arg1AST, ast.arg2(), engine));
        }
        return F.booleSymbol(test(arg1AST));
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public boolean test(IAST ast) {
      return ast.compareAdjacent((x, y) -> x.isLEOrdered(y));
    }

    /**
     * Test the ordering of elements with the <code>comparatorHead</code> as head of a binary
     * predicate: <code>comparatorHead(x,y)</code>.
     * 
     * @param ast
     * @param comparatorHead
     * @param engine
     * @return
     */
    private static boolean test(final IAST ast, final IExpr comparatorHead,
        final EvalEngine engine) {
      return ast.compareAdjacent((x, y) -> comparatorBiPredicate(comparatorHead, x, y, engine));
    }

    private static boolean comparatorBiPredicate(final IExpr comparatorHead, final IExpr x,
        final IExpr y, final EvalEngine engine) {
      IExpr predicateResult = engine.evaluate(F.binaryAST2(comparatorHead, x, y));
      if (predicateResult.isFalse() || predicateResult.isMinusOne()) {
        return false;
      }
      // all other values are interpreted as "x and y are in order"
      return true;
    }
  }


  /**
   *
   *
   * <pre>
   * Operate(p, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>p</code> to the head of <code>expr</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Operate(p, expr, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>p</code> to the <code>n</code>th head of <code>expr</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Operate(p, f(a, b))
   * p(f)[a,b]
   * </pre>
   *
   * <p>
   * The default value of <code>n</code> is <code>1</code>:
   *
   * <pre>
   * &gt;&gt; Operate(p, f(a, b), 1)
   * p(f)[a,b]
   * </pre>
   *
   * <p>
   * With <code>n = 0</code>, <code>Operate</code> acts like <code>Apply</code>:
   *
   * <pre>
   * &gt;&gt; Operate(p, f(a)[b][c], 0)
   * p(f(a)[b][c])
   *
   * &gt;&gt; Operate(p, f(a)[b][c])
   * p(f(a)[b])[c]
   *
   * &gt;&gt; Operate(p, f(a)[b][c], 1)
   * p(f(a)[b])[c]
   *
   * &gt;&gt; Operate(p, f(a)[b][c], 2)
   * p(f(a))[b][c]
   *
   * &gt;&gt; Operate(p, f(a)[b][c], 3)
   * p(f)[a][b][c]
   *
   * &gt;&gt; Operate(p, f(a)[b][c], 4)
   * f(a)[b][c]
   *
   * &gt;&gt; Operate(p, f)
   * f
   *
   * &gt;&gt; Operate(p, f, 0)
   * p(f)
   * </pre>
   *
   * <p>
   * Non-negative integer expected at position <code>3</code> in <code>Operate(p, f, -1)</code>.
   *
   * <pre>
   * &gt;&gt; Operate(p, f, -1)
   * Operate(p, f, -1)
   * </pre>
   */
  private static final class Operate extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int headDepth = 1;
      if (ast.isAST3()) {
        if (!ast.arg3().isInteger()) {
          return F.NIL;
        }
        IInteger depth = (IInteger) ast.arg3();
        if (depth.isNegative()) {
          // Non-negative integer expected.
          return Errors.printMessage(ast.topHead(), "intnn", F.CEmptyList, engine);
        }

        headDepth = depth.toIntDefault();
        if (F.isNotPresent(headDepth)) {
          return F.NIL;
        }
      }

      IExpr p = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (headDepth == 0) {
        // act like Apply()
        return F.unaryAST1(p, arg2);
      }

      if (!arg2.isAST()) {
        return arg2;
      }

      IExpr expr = arg2;
      for (int i = 1; i < headDepth; i++) {
        expr = expr.head();
        if (!expr.isAST()) {
          // headDepth is higher than the depth of heads in arg2
          // return arg2 unmodified.
          return arg2;
        }
      }

      // A series cannot hold a copy of itself, so copyAppendable() answers NIL for one - and
      // applying a new head is exactly what Operate does, which leaves a series no longer a
      // series. Carry on with the plain expression it is equivalent to, which is what the answer
      // has to be anyway; without this the NIL reaches head.head() below.
      IAST operand =
          (arg2 instanceof ASTSeriesData) ? ((ASTSeriesData) arg2).toPlainAST() : (IAST) arg2;
      IASTAppendable result = operand.copyAppendable();
      if (result.isNIL()) {
        return F.NIL;
      }
      IASTAppendable last = result;
      IASTAppendable head = result;

      for (int i = 1; i < headDepth; i++) {
        IExpr nextHead = head.head();
        IASTAppendable copy = nextHead.isAST() ? ((IAST) nextHead).copyAppendable() : F.NIL;
        if (copy.isNIL()) {
          return F.NIL;
        }
        head = copy;
        last.set(0, head);
        last = head;
      }

      head.set(0, F.unaryAST1(p, head.head()));
      return result;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   * <code>ParallelMap(f, expr)</code> applies <code>f</code> to the elements of <code>expr</code>
   * on several threads at the same time, through the kernels of {@code ParallelTable}: the user's
   * symbols are copied for each thread and their definitions distributed. A level specification,
   * <code>Heads-&gt;True</code>, a held head, an association or a sparse array are mapped as
   * <code>Map</code> does it, on this thread.
   */
  private static class ParallelMap extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Heads -> ..., Method -> ..., DistributedContexts -> ..., ProgressReporting -> ...
      int last = ast.argSize();
      boolean includeHeads = false;
      IASTAppendable parallelOptions = F.ListAlloc();
      while (last > 2 && ast.get(last).isRuleAST() && ast.get(last).first().isSymbol()) {
        String name =
            ((ISymbol) ast.get(last).first()).getSymbolName().toLowerCase(java.util.Locale.US);
        if (name.equals("heads")) {
          includeHeads = ast.get(last).second().isTrue();
        } else if (name.equals("method") || name.equals("distributedcontexts")
            || name.equals("progressreporting")) {
          parallelOptions.append(ast.get(last));
        } else {
          break;
        }
        last--;
      }
      if (last < 2 || last > 3) {
        return F.NIL;
      }
      final IExpr f = ast.arg1();
      final IExpr expr = ast.arg2();
      if (last == 2) {
        if (expr.isSparseArray()) {
          return ((ISparseArray) expr).map(x -> F.unaryAST1(f, x));
        }
        if (!includeHeads) {
          IExpr result = parallelMap(f, expr, parallelOptions, engine);
          if (result.isPresent()) {
            return result;
          }
        }
      }
      VisitorLevelSpecification level;
      if (last == 3) {
        level =
            new VisitorLevelSpecification(x -> F.unaryAST1(f, x), ast.arg3(), includeHeads, engine);
      } else {
        level = new VisitorLevelSpecification(x -> F.unaryAST1(f, x), 1, includeHeads);
      }
      return expr.accept(level).orElse(expr);
    }

    /**
     * <code>h(f(e1), f(e2), ...)</code> evaluated as
     * <code>ParallelTable(With({w=v}, f(w)), {v, {e1, e2, ...}})</code>; <code>With</code> puts
     * each element into <code>f(...)</code> as it is, so a held <code>f</code> gets the element and
     * not the variable.
     *
     * @return {@link F#NIL} if <code>expr</code> is mapped on this thread
     */
    private static @AllowNIL IExpr parallelMap(IExpr f, IExpr expr, IAST parallelOptions, EvalEngine engine) {
      if (!expr.isAST() || expr.argSize() < 2 || expr.isAssociation() || !expr.head().isSymbol()) {
        return F.NIL;
      }
      final IAST elements = (IAST) expr;
      final ISymbol head = (ISymbol) elements.head();
      if ((head.getAttributes() & (ISymbol.HOLDALL | ISymbol.HOLDALLCOMPLETE)) != 0) {
        // the elements of Hold(...) must not be evaluated
        return F.NIL;
      }
      final String suffix = EvalEngine.uniqueName("$");
      final ISymbol v = F.Dummy("v" + suffix);
      final ISymbol w = F.Dummy("w" + suffix);
      IASTAppendable parallelTable = F.ast(S.ParallelTable, parallelOptions.argSize() + 2);
      parallelTable.append(F.With(F.list(F.Set(w, v)), F.unaryAST1(f, w)));
      parallelTable.append(F.list(v, elements.setAtCopy(0, S.List)));
      parallelTable.appendArgs(parallelOptions);
      IExpr result = engine.evaluate(parallelTable);
      if (!result.isList() || result.argSize() != elements.argSize()) {
        // ParallelTable didn't run, for example in the sandbox
        return F.NIL;
      }
      return ((IAST) result).setAtCopy(0, head);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }


  /**
   * <code>Parallelize(expr)</code> evaluates a <code>Table</code>, a <code>Map</code> or a
   * <code>Select</code> as <code>ParallelTable</code>, <code>ParallelMap</code> or
   * <code>ParallelSelect</code> with the given options, and any other expression as it is.
   */
  private static final class Parallelize extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr expr = ast.arg1();
      IAST options = ast.rest();
      if (!options.forAll(x -> x.isRuleAST())) {
        return F.NIL;
      }
      IExpr parallelHead = F.NIL;
      if (expr.isAST(S.Table)) {
        parallelHead = S.ParallelTable;
      } else if (expr.isAST(S.Map, 3)) {
        parallelHead = S.ParallelMap;
      } else if (expr.isAST(S.Select, 3, 4)) {
        parallelHead = S.ParallelSelect;
      }
      if (parallelHead.isNIL()) {
        return expr;
      }
      IASTAppendable parallel = F.ast(parallelHead, expr.argSize() + options.argSize());
      parallel.appendArgs((IAST) expr);
      parallel.appendArgs(options);
      return parallel;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_INFINITY;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDFIRST);
    }
  }

  /**
   * <code>ParallelSelect(list, crit)</code> and <code>ParallelSelect(list, crit, n)</code> test the
   * elements on several threads, through <code>ParallelMap</code>, and give the same elements as
   * <code>Select</code>.
   */
  private static final class ParallelSelect extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int last = ast.argSize();
      IASTAppendable map = F.ast(S.ParallelMap, ast.argSize());
      map.append(ast.arg2());
      map.append(ast.arg1());
      while (last > 2 && ast.get(last).isRuleAST()) {
        map.append(ast.get(last--));
      }
      if (last > 3) {
        return F.NIL;
      }
      IExpr select = ast.copyUntil(last + 1).setAtCopy(0, S.Select);
      if (!ast.arg1().isList() || ast.arg1().argSize() < 2) {
        return select;
      }
      IExpr tests = engine.evaluate(map);
      if (!tests.isList() || tests.argSize() != ast.arg1().argSize()) {
        return select;
      }
      IAST list = (IAST) ast.arg1();
      IASTAppendable selected = F.ListAlloc(list.argSize());
      for (int i = 1; i < list.size(); i++) {
        if (tests.getAt(i).isTrue()) {
          selected.append(list.get(i));
        }
      }
      if (last == 3) {
        return F.ternaryAST3(S.Select, selected, F.Function(S.True), ast.arg3());
      }
      return selected;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }
  }

  private static final class PatternOrder extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.size() == 3) {
        IExpr arg1 = ast.arg1();
        IExpr arg2 = ast.arg2();
        final PatternMatcherAndEvaluator pmEvaluator1 =
            new PatternMatcherAndEvaluator(arg1, S.Null);
        final PatternMatcherAndEvaluator pmEvaluator2 =
            new PatternMatcherAndEvaluator(arg2, S.Null);
        // IPatternMap patternMap1 = pmEvaluator1.getPatternMap();
        // IPatternMap patternMap2 = pmEvaluator2.getPatternMap();

        int[] priority1 = new int[] {IPatternMap.DEFAULT_RULE_PRIORITY};
        IPatternMap.determinePatterns(arg1, priority1, null);
        // patternMap1.determinePatterns(arg1, priority1);
        int[] priority2 = new int[] {IPatternMap.DEFAULT_RULE_PRIORITY};
        IPatternMap.determinePatterns(arg2, priority2, null);
        // patternMap2.determinePatterns(arg2, priority2);
        if (pmEvaluator1.isRuleWithoutPatterns()) {
          if (pmEvaluator2.isRuleWithoutPatterns()) {
            return F.ZZ(-1 * arg1.compareTo(arg2));
          }
          return F.C1;
        }
        if (pmEvaluator2.isRuleWithoutPatterns()) {
          return F.CN1;
        }
        if (priority1[0] > priority2[0]) {
          return F.C1;
        } else if (priority1[0] < priority2[0]) {
          return F.CN1;
        }

        return F.ZZ(pmEvaluator1.equivalentLHS(pmEvaluator2));
      }
      return F.NIL;
    }
  }


  /** Implements both the <code>Exit()</code> and <code>Quit()</code> function. */
  private static final class QuitExit extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return quitEngine(ast, engine);
    }

    private static IExpr quitEngine(final IAST ast, EvalEngine engine) {
      if (Config.PROCESS_MODE) {
        // Symja owns the process, so Exit[] ends it the way wolframscript does. The console turns
        // this into System.exit().
        int exitCode = 0;
        if (ast.isAST1()) {
          int value = ast.arg1().toMachineInt();
          if (value < 0) {
            return Errors.printMessage(ast.topHead(), "intnn", F.CEmptyList, engine);
          }
          exitCode = value;
        }
        throw new ExitException(exitCode);
      }
      EvalEngine newEngine = new EvalEngine("", engine.getRecursionLimit(),
          engine.getIterationLimit(), null, null, engine.isRelaxedSyntax());
      engine.setPrintStreamsOf(engine);

      EvalHistory lch = engine.getEvalHistory();
      if (lch != null) {
        newEngine.setOutListDisabled(false, lch.getHistoryLength());
      }
      EvalEngine.setReset(newEngine);
      if (ast.isAST1()) {
        int value = ast.arg1().toMachineInt();
        if (value < 0) {
          return Errors.printMessage(ast.topHead(), "intnn", F.CEmptyList, newEngine);
        }
        if (value > 0) {
          return F.ZZ(value);
        }
      }
      return S.Null;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_1;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.HOLDALL);
    }
  }


  private static class ReverseSort extends Sort {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg2 = F.NIL;
      Comparator<IExpr> comparator = Comparators.CANONICAL_COMPARATOR;
      if (ast.isAST2()) {
        arg2 = ast.arg2();
        comparator = new Predicates.IsBinaryFalse(arg2);
      }
      comparator = Comparators.reversedComparator(comparator);
      return super.sortByComparator(comparator, ast, engine);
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
   * Scan(f, expr)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> to each element of <code>expr</code> and returns 'Null'.
   *
   * </blockquote>
   *
   * <pre>
   * Scan(f, expr, levelspec)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * applies <code>f</code> to each level specified by <code>levelspec</code> of <code>expr
   * </code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Scan(Print, {1, 2, 3})
   *  1
   *  2
   *  3
   * &gt;&gt; Scan(Print, f(g(h(x))), 2)
   *  h(x)
   *  g(h(x))
   * &gt;&gt; Scan(Print)({1, 2})
   *  1
   *  2
   * &gt;&gt; Scan(Return, {1, 2})
   * 1
   * </pre>
   */
  private static final class Scan extends Map {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, final int argSize, final IExpr[] option,
        final EvalEngine engine, IAST originalAST) {
      if (argSize >= 2) {
        int lastIndex = argSize;
        boolean includeHeads = option[0].isTrue();
        // if (argSize > 2) {
        // final OptionArgs options = new OptionArgs(ast.topHead(), ast, lastIndex, engine);
        // IExpr option = options.getOption(S.Heads);
        // if (option.isPresent()) {
        // lastIndex--;
        // if (option.isTrue()) {
        // includeHeads = true;
        // }
        // }
        // }

        try {
          IExpr arg1 = ast.arg1();
          IExpr arg2 = ast.arg2();
          if (lastIndex == 3) {
            IASTAppendable result = F.ListAlloc(10);
            java.util.function.Function<IExpr, IExpr> sf = x -> {
              IAST a = F.unaryAST1(arg1, x);
              result.append(a);
              return F.NIL;
            };
            VisitorLevelSpecification level =
                new VisitorLevelSpecification(sf, ast.get(lastIndex), includeHeads, engine);
            arg2.accept(level);
            result.forEach(result.size(), x -> engine.evaluate(x));
          } else {
            if (arg2.isASTOrAssociation()) {
              ((IAST) arg2).forEach(x -> engine.evaluate(F.unaryAST1(arg1, x)),
                  includeHeads ? 0 : 1);
            }
          }
          return S.Null;
        } catch (final ReturnException e) {
          if (!e.isFor(S.Scan)) {
            throw e;
          }
          return e.getValue();
          // don't catch Throw[] here !
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      // the second argument is the expression, also if it is the rule Heads->False
      return ast.argSize() == 2 && ast.head().isSymbol() ? ARGS_2_3 : ARGS_1_3_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, S.Heads, S.False);
    }
  }


  /**
   *
   *
   * <pre>
   * Sort(list)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sorts $list$ (or the leaves of any other expression) according to canonical ordering.
   *
   * </blockquote>
   *
   * <pre>
   * Sort(list, p)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sorts using <code>p</code> to determine the order of two elements.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Sort({4, 1.0, a, 3+I})
   * {1.0,4,3+I,a}
   * </pre>
   */
  private static class Sort extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg2 = F.NIL;
      Comparator<IExpr> comparator = null;
      if (ast.isAST2()) {
        arg2 = ast.arg2();
        comparator = new Predicates.IsBinaryFalse(arg2);
      }
      if (ast.arg1() instanceof IPatternObject) {
        // a pattern object has the parts of its FullForm
        return evaluate(ast.setAtCopy(1, ((IPatternObject) ast.arg1()).toFullFormAST()), engine);
      }
      IExpr arg1 = IASTDataset.normalizeDataset(ast.arg1());
      if (ast.isAST2() && arg1 == ast.arg1() && arg1.isASTOrAssociation()) {
        return sortByPredicate((IAST) arg1, arg2, engine);
      }
      if (comparator == null && arg1.isList() && !arg1.isAssociation()
          && ((IAST) arg1).exists(x -> x.isQuantity())) {
        // quantities order by magnitude, not canonically - see Comparators.QuantityComparator.
        // Scanning for one first keeps every other Sort on its existing fast path.
        comparator = new Comparators.QuantityComparator(engine);
      }
      if (arg1 != ast.arg1()) {
        // a Dataset walks as rows, not as a structure, and gives a Dataset back - see
        // IASTDataset#normalizeDataset and IASTDataset#restoreDataset
        return IASTDataset
            .restoreDataset(sortByComparator(comparator, ast.setAtCopy(1, arg1), engine));
      }
      return sortByComparator(comparator, ast, engine);
    }

    /**
     * <code>Sort(list, p)</code>: a merge sort which keeps <code>a</code> before <code>b</code>
     * unless <code>p(a, b)</code> is <code>False</code>, see {@link PredicateSort}. The values of
     * an association are sorted, and its rules are reordered with them.
     */
    private static IExpr sortByPredicate(IAST list, IExpr p, EvalEngine engine) {
      final int n = list.argSize();
      final boolean association = list.isAssociation();
      final IExpr[] elements = new IExpr[n];
      for (int i = 0; i < n; i++) {
        elements[i] = association ? list.getRule(i + 1).second() : list.get(i + 1);
      }
      final int[] permutation = PredicateSort.permutation(elements, p, engine);
      if (association) {
        final IASTAppendable rules = F.ListAlloc(n);
        for (int j : permutation) {
          rules.append(list.getRule(j + 1));
        }
        return F.assoc(rules);
      }
      final IASTAppendable result = F.ast(list.head(), n);
      for (int j : permutation) {
        result.append(elements[j]);
      }
      return result;
    }

    protected static IExpr sortByComparator(Comparator<IExpr> comparator, final IAST ast,
        EvalEngine engine) {
      if (ast.arg1().isASTOrAssociation()) {
        IAST arg1 = (IAST) ast.arg1();
        if (comparator == null) {
          if (arg1.hasFlag(Flag.IS_SORTED)) {
            return arg1;
          }
          if (arg1.isAssociation()) {
            return ((IAssociation) arg1).sort();
          }
        } else {
          if (arg1.isAssociation()) {
            return ((IAssociation) arg1).sort(comparator);
          }
        }
        final IASTMutable shallowCopy = ((IAST) ast.arg1()).copy();
        if (shallowCopy.size() <= 2) {
          return shallowCopy;
        }
        try {
          if (comparator == null) {
            EvalAttributes.sort(shallowCopy);
          } else {
            // use the 2nd argument as a head for the comparator operation:
            EvalAttributes.sort(shallowCopy, comparator);
          }
          return shallowCopy;
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.Sort, rex, engine);
        }
      } else {
        // Nonatomic expression expected at position `1` in `2`.
        return Errors.printPositionMessage(ast.topHead(), "normal", ast, 1, engine);
      }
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
   * <code>Sort(list, f)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * sorts <code>list</code> (or the leaves of any other expression) according to canonical ordering
   * of the keys that are extracted from the <code>list</code>'s elements using <code>f
   * </code>. Chunks of leaves that appear the same under <code>f</code> are sorted according to
   * their natural order (without applying <code>f</code>).
   *
   * </blockquote>
   *
   * <pre>
   * <code>Sort(f)
   * </code>
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * creates an operator function that, when applied, sorts by <code>f</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * <code>&gt;&gt; SortBy({{5, 1}, {10, -1}}, Last)
   * {{10,-1},{5,1}}
   *
   * &gt;&gt; SortBy(Total)[{{5, 1}, {10, -9}}]
   * {{10,-9},{5,1}}
   * </code>
   * </pre>
   */
  /**
   * Whether <code>f</code> is a list <code>{f1, f2, ...}</code> of functions to sort by. The empty
   * list has no function which compares the elements: they are in canonical order.
   */
  public static boolean isFunctionList(IExpr f) {
    return f.isList() && f.argSize() > 0;
  }

  /**
   * The value which <code>SortBy</code> and its relatives compare for <code>element</code>:
   * <code>f(element)</code>, or <code>{f1(element), f2(element), ...}</code> for a list of
   * functions.
   */
  public static IExpr sortKey(IExpr f, IExpr element, EvalEngine engine) {
    return isFunctionList(f)
        ? ((IAST) f).map(g -> engine.evaluate(F.unaryAST1(g, element)))
        : engine.evaluate(F.unaryAST1(f, element));
  }

  private static class SortBy extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST2() || ast.isAST3()) {
        try {
          if (ast.isAST2() && ast.arg1().isDataset()) {
            List<String> listOfStrings = Convert.toStringList(ast.arg2());
            if (listOfStrings != null) {
              // column names: sort the dataset on those columns and stay a dataset
              return ((IASTDataset) ast.arg1()).groupBy(listOfStrings);
            }
            // anything else is a function to sort the rows by, and this used to give up here.
            // A Dataset back, as the column-name form above gives - see IASTDataset#restoreDataset
            return IASTDataset.restoreDataset(engine.evaluate(
                F.binaryAST2(S.SortBy, ((IASTDataset) ast.arg1()).normal(false), ast.arg2())));
          }
          if (ast.arg1().isASTOrAssociation()) {
            final IAST arg1 = (IAST) ast.arg1();
            final IExpr arg2 = ast.arg2();

            // sort a list of indices. after sorting, we reorder the leaves.
            // elements with the same f(x) are in the canonical order of the elements, the rules of
            // an association: SortBy({{1,"b"},{1,"a"}}, First) is {{1,"a"},{1,"b"}}
            // SortBy(list, {f1, f2, ...}): f2 decides between elements with the same f1(x), and
            // elements with the same values of all functions stay in the order of list
            final boolean functionList = isFunctionList(arg2);
            IASTAppendable sortAST = F.mapRange(1, arg1.size(), i -> {
              IExpr unary = sortKey(arg2, arg1.get(i), engine);
              IExpr element = arg1.isAssociation() ? arg1.getRule(i) : arg1.get(i);
              return F.List(unary, element, F.ZZ(i));
            });
            if (functionList) {
              final IExpr p = ast.isAST3() ? ast.arg3() : F.NIL;
              // the reverse order of the values, but not of the elements with equal values
              sortAST = stableSort(sortAST, (right, left) -> reverse() //
                  ? isBefore(left, right, p, engine)
                  : isBefore(right, left, p, engine));
            } else if (ast.isAST3()) {
              // SortBy(list, f, p): x before y if p(f(x), f(y)) is True, elements with equal f(x)
              // stay in the order of list
              final IExpr p = ast.arg3();
              sortAST = stableSort(sortAST,
                  (right, left) -> engine.evaluate(F.binaryAST2(p, right, left)).isTrue());
            } else {
              EvalAttributes.sort(sortAST);
            }
            if (reverse() && !functionList) {
              for (int i = 1, j = sortAST.argSize(); i < j; i++, j--) {
                IExpr t = sortAST.get(i);
                sortAST.set(i, sortAST.get(j));
                sortAST.set(j, t);
              }
            }

            return F.mapFunction(arg1.head(), sortAST, t -> {
              int sortedIndex = ((IAST) t).arg3().toIntDefault(-1);
              if (sortedIndex < 0) {
                // stop iterating and return fFalse
                return null;
              }
              return arg1.getRule(sortedIndex);
            });
          } else {
            // Nonatomic expression expected at position `1` in `2`.
            return Errors.printPositionMessage(S.SortBy, "normal", ast, 1, engine);
          }
        } catch (ValidateException ve) {
          return Errors.printMessage(S.SortBy, ve, engine);
        } catch (RuntimeException rex) {
          Errors.rethrowsInterruptException(rex);
          return Errors.printMessage(S.SortBy, rex, engine);
        }
      }
      return F.NIL;
    }

    /**
     * Whether the values <code>right</code> of <code>{f1, f2, ...}</code> are before the values
     * <code>left</code>: the first function whose values differ decides.
     *
     * @param p the ordering function, or {@link F#NIL} for the canonical order
     */
    private static boolean isBefore(IExpr right, IExpr left, IExpr p, EvalEngine engine) {
      final IAST rightValues = (IAST) right;
      final IAST leftValues = (IAST) left;
      for (int i = 1; i < rightValues.size(); i++) {
        final IExpr r = rightValues.get(i);
        final IExpr l = leftValues.get(i);
        if (p.isNIL()) {
          final int c = r.compareTo(l);
          if (c != 0) {
            return c < 0;
          }
        } else {
          final boolean before = engine.evaluate(F.binaryAST2(p, r, l)).isTrue();
          if (before != engine.evaluate(F.binaryAST2(p, l, r)).isTrue()) {
            return before;
          }
        }
      }
      return false;
    }

    /**
     * A stable merge sort of the <code>{f(x), x, i}</code> triples: the right element goes first
     * only if <code>isBefore(f(right), f(left))</code>.
     */
    private static IASTAppendable stableSort(IASTAppendable triples,
        BiPredicate<IExpr, IExpr> isBefore) {
      int n = triples.argSize();
      IExpr[] elements = new IExpr[n];
      for (int i = 0; i < n; i++) {
        elements[i] = triples.get(i + 1);
      }
      IExpr[] buffer = new IExpr[n];
      mergeSort(elements, buffer, 0, n, isBefore);
      IASTAppendable result = F.ListAlloc(n);
      for (IExpr e : elements) {
        result.append(e);
      }
      return result;
    }

    private static void mergeSort(IExpr[] elements, IExpr[] buffer, int from, int to,
        BiPredicate<IExpr, IExpr> isBefore) {
      if (to - from < 2) {
        return;
      }
      int middle = (from + to) >>> 1;
      mergeSort(elements, buffer, from, middle, isBefore);
      mergeSort(elements, buffer, middle, to, isBefore);
      int left = from;
      int right = middle;
      int k = from;
      while (left < middle && right < to) {
        OperationSystem.checkInterrupt();
        if (isBefore.test(elements[right].first(), elements[left].first())) {
          buffer[k++] = elements[right++];
        } else {
          buffer[k++] = elements[left++];
        }
      }
      while (left < middle) {
        buffer[k++] = elements[left++];
      }
      while (right < to) {
        buffer[k++] = elements[right++];
      }
      System.arraycopy(buffer, from, elements, from, to - from);
    }

    /** Whether the sorted elements are reversed, as by <code>ReverseSortBy</code>. */
    protected boolean reverse() {
      return false;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3_1;
    }
  }

  /**
   * <code>ReverseSortBy(list, f)</code> - the elements of <code>list</code> in the reverse order of
   * <code>SortBy(list, f)</code>.
   */
  private static final class ReverseSortBy extends SortBy {
    @Override
    protected boolean reverse() {
      return true;
    }

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      if (ast.isAST2() && ast.arg1().isDataset()) {
        return F.NIL;
      }
      return super.evaluate(ast, engine);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2_1;
    }
  }


  /**
   *
   *
   * <pre>
   * Symbol
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * is the head of symbols.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Head(x)
   * Symbol
   * </pre>
   *
   * <p>
   * You can use <code>Symbol</code> to create symbols from strings:
   *
   * <pre>
   * &gt;&gt; Symbol("x") + Symbol("x")
   * 2*x
   * &gt;&gt; {\[Eta], \[CapitalGamma]\[Beta], Z\[Infinity], \[Angle]XYZ, \[FilledSquare]r, i\[Ellipsis]j}
   * {\u03b7, \u0393\u03b2, Z\u221e, \u2220XYZ, \u25a0r, i\u2026j}
   * </pre>
   */
  private static class Symbol extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isString()) {
        String name = ast.arg1().toString();
        // a name with a leading context mark is in the current context
        String withoutMark = name.startsWith("`") ? name.substring(1) : name;
        if (!isSymbolName(withoutMark)) {
          // The string `1` cannot be used for a symbol name. A symbol name must start with a
          // letter followed by letters and numbers.
          return Errors.printMessage(S.Symbol, "symname", F.list(ast.arg1()), engine);
        }
        return F.symbol(withoutMark, engine);
      }
      // String expected at position `1` in `2`.
      return Errors.printPositionMessage(S.Symbol, "string", ast, 1, engine);
    }

    /**
     * Whether each part of a name between the context marks starts with a letter or
     * <code>$</code>, followed by letters, digits and <code>$</code>.
     */
    private static boolean isSymbolName(String name) {
      if (name.isEmpty()) {
        return false;
      }
      for (String part : name.split("`", -1)) {
        if (part.isEmpty()) {
          return false;
        }
        final char first = part.charAt(0);
        if (!Character.isLetter(first) && first != '$') {
          return false;
        }
        for (int i = 1; i < part.length(); i++) {
          final char ch = part.charAt(i);
          if (!Character.isLetterOrDigit(ch) && ch != '$') {
            return false;
          }
        }
      }
      return true;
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
   * SymbolName(s)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * returns the name of the symbol <code>s</code> (without any leading context name).
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; SymbolName(x)  // InputForm
   * "x"
   * &gt;&gt; SymbolName(a`b`x)  // InputForm
   * "x"
   * </pre>
   */
  private static class SymbolName extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isSymbol()) {
        // the name without its context: a`b`c is "c"
        return F.stringx(((ISymbol) ast.arg1()).getSymbolName());
      }
      // Argument `1` at position `2` is expected to be a symbol.
      return Errors.printMessage(S.SymbolName, "sym", F.list(ast.arg1(), F.C1), engine);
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
   * Thread(f(args))
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * threads <code>f</code> over any lists that appear in <code>args</code>.
   *
   * </blockquote>
   *
   * <pre>
   * Thread(f(args), h)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * threads over any parts with head <code>h</code>.
   *
   * </blockquote> *
   * 
   * <pre>
   * Thread(f(args), h, n)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * threads <code>f</code> over any parts with head <code>h</code> that appear in the sequence
   * specified by <code>n</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Thread(f({a, b, c}))
   * {f(a),f(b),f(c)}
   *
   * &gt;&gt; Thread(f({a, b, c}, t))
   * {f(a,t),f(b,t),f(c,t)}
   *
   * &gt;&gt; Thread(f(a + b + c), Plus)
   * f(a)+f(b)+f(c)
   * * &gt;&gt; Thread(g({1, 2}, {3, 4}, {5, 6}), List, 2)
   * {g(1, 3, {5, 6}), g(2, 4, {5, 6})}
   * * &gt;&gt; Thread(f({a, b}, {c, d}, {e, g}), List, {2, 3})
   * {f({a, b}, c, e), f({a, b}, d, g)}
   * </pre>
   */
  private static final class Thread extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1().isAST())) {
        // an atom has no arguments to thread over
        return ast.arg1();
      }
      IExpr head = S.List;
      if (ast.argSize() >= 2) {
        head = ast.arg2();
      }
      IExpr seqSpec = null;
      if (ast.argSize() == 3) {
        seqSpec = ast.arg3();
      }

      IAST list = (IAST) ast.arg1();
      if (head == S.List && list.exists(x -> x instanceof ISparseArray)) {
        // a sparse array is threaded over like its nested list
        list = list.map(x -> x instanceof ISparseArray ? ((ISparseArray) x).normal(false) : F.NIL,
            1);
      }
      if (list.size() > 1) {
        boolean[] mask = threadMask(list, seqSpec, engine);
        if (mask == null) {
          return F.NIL;
        }
        return threadList(list, head, list.head(), mask).orElse(list);
      }
      return F.NIL;
    }

    /**
     * Mark the argument positions of <code>list</code> selected by the sequence specification.
     *
     * @param list the expression whose arguments are threaded over
     * @param seqSpec the sequence specification (<code>null</code>, <code>All</code>,
     *        <code>None</code>, <code>n</code>, <code>-n</code>, <code>{n}</code>,
     *        <code>{m,n}</code> or <code>{m,n,s}</code>)
     * @param engine the evaluation engine
     * @return the mask indexed by argument position, or <code>null</code> if the specification is
     *         invalid or selects positions beyond the arguments (a message is printed then)
     */
    private static boolean[] threadMask(final IAST list, IExpr seqSpec, EvalEngine engine) {
      final int argSize = list.argSize();
      boolean[] mask = new boolean[list.size()];
      if (seqSpec == null || seqSpec == S.All) {
        Arrays.fill(mask, 1, mask.length, true);
        return mask;
      }
      if (seqSpec == S.None) {
        return mask;
      }
      int from;
      int to;
      int step = 1;
      if (seqSpec.isInteger()) {
        int n = seqSpec.toIntDefault();
        if (n == Integer.MIN_VALUE) {
          return null;
        }
        from = n >= 0 ? 1 : n;
        to = n >= 0 ? n : -1;
      } else if (seqSpec.isList() && seqSpec.argSize() >= 1 && seqSpec.argSize() <= 3) {
        IAST seqList = (IAST) seqSpec;
        from = seqList.arg1().toIntDefault();
        to = seqList.isAST1() ? from : seqList.arg2().toIntDefault();
        if (seqList.isAST3()) {
          step = seqList.arg3().toIntDefault();
        }
        if (from == Integer.MIN_VALUE || to == Integer.MIN_VALUE || step == Integer.MIN_VALUE
            || step <= 0) {
          return null;
        }
      } else {
        return null;
      }
      int start = from < 0 ? argSize + from + 1 : from;
      int end = to < 0 ? argSize + to + 1 : to;
      if (start < 1 || end > argSize || start > end + 1) {
        // Cannot thread over positions `1` through `2` in `3`.
        Errors.printMessage(S.Thread, "tpos", F.List(F.ZZ(from), F.ZZ(to), list), engine);
        return null;
      }
      for (int i = start; i <= end; i += step) {
        mask[i] = true;
      }
      return mask;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    /**
     * Thread through all lists in the arguments of the IAST. example: Thread(g({1, 2}, {3, 4}, {5,
     * 6}), List, 2) ==> {g(1, 3, {5, 6}), g(2, 4, {5, 6})}
     *
     * @param list the arguments
     * @param head the head over which to thread
     * @param mapHead the arguments head (typically <code>ast.head()</code>)
     * @param mask the argument positions to thread over, indexed by argument position
     * @return
     */
    private static @AllowNIL IExpr threadList(final IAST list, IExpr head, IExpr mapHead, boolean[] mask) {
      int argSize = list.argSize();
      int listLength = -1;
      for (int i = 1; i <= argSize; i++) {
        if (mask[i] && list.get(i).isAST() && list.get(i).head().equals(head)) {
          int len = ((IAST) list.get(i)).argSize();
          if (listLength == -1) {
            listLength = len;
          } else if (listLength != len) {
            // Objects of unequal length in `1` cannot be combined.
            Errors.printMessage(S.Thread, "tdlen", F.list(list), EvalEngine.get());
            return F.NIL;
          }
        }
      }

      if (listLength == -1) {
        // No modifications necessary
        return F.NIL;
      }

      IASTAppendable result;
      if (head == S.List) {
        result = F.ListAlloc(listLength);
      } else {
        result = F.ast(head, listLength);
      }

      for (int j = 1; j <= listLength; j++) {
        IASTAppendable mapAST = F.ast(mapHead, argSize);
        for (int i = 1; i <= argSize; i++) {
          if (mask[i] && list.get(i).isAST() && list.get(i).head().equals(head)) {
            mapAST.append(((IAST) list.get(i)).get(j));
          } else {
            mapAST.append(list.get(i));
          }
        }
        result.append(mapAST);
      }

      return result;
    }
  }


  /**
   *
   *
   * <pre>
   * Through(p(f)[x])
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives <code>p(f(x))</code>.
   *
   * </blockquote>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Through(f(g)[x])
   * f(g(x))
   *
   * &gt;&gt; Through(p(f, g)[x])
   * p(f(x), g(x))
   *
   * &gt;&gt; Through(p(f, g)[x, y])
   * p(f(x, y), g(x, y))
   *
   * &gt;&gt; Through(p(f, g)[])
   * p(f(), g())
   *
   * &gt;&gt; Through(p(f, g))
   * Through(p(f, g))
   *
   * &gt;&gt; Through(f()[x])
   * f()
   * </pre>
   */
  private static class Through extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg1().isAST()) {
        IAST arg1AST = (IAST) ast.arg1();
        IExpr arg1Head = arg1AST.head();
        if (arg1Head.isAST()) {

          final IAST arg1HeadAST = (IAST) arg1Head;
          final IExpr head = arg1HeadAST.head();
          if (ast.isAST2() && !head.equals(ast.arg2())) {
            return arg1AST;
          }

          return F.mapFunction(head, arg1HeadAST, t -> arg1AST.apply(t));
        }
        return arg1AST;
      }
      return ast.arg1();
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

  }

  public static IExpr apply(IExpr f, IExpr expr, VisitorLevelSpecification level) {
    if (expr.isASTOrAssociation()) {
      return ((IAST) expr).acceptChecked(level).orElse(expr);
    }
    if (f.isFunction()) {
      return F.unaryAST1(f, expr);
    }
    return expr;
  }

  public static void initialize() {
    Initializer.init();
  }

  private StructureFunctions() {}
}
