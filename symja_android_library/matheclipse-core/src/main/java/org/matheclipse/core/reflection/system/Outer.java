package org.matheclipse.core.reflection.system;

import java.util.Arrays;
import java.util.function.Consumer;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.IFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.parser.trie.Trie;
import org.matheclipse.parser.trie.TrieNode;

/**
 *
 *
 * <pre>
 * Outer(f, x, y)
 * </pre>
 *
 * <blockquote>
 *
 * <p>
 * computes a generalised outer product of <code>x</code> and <code>y</code>, using the function
 * <code>f</code> in place of multiplication.
 *
 * </blockquote>
 *
 * <pre>
 * &gt;&gt; Outer(f, {a, b}, {1, 2, 3})
 * {{f(a, 1), f(a, 2), f(a, 3)}, {f(b, 1), f(b, 2), f(b, 3)}}
 * </pre>
 *
 * <p>
 * Outer product of two matrices:
 *
 * <pre>
 * &gt;&gt; Outer(Times, {{a, b}, {c, d}}, {{1, 2}, {3, 4}})
 * {{{{a, 2 a}, {3 a, 4 a}}, {{b, 2 b}, {3 b, 4 b}}}, {{{c, 2 c}, {3 c, 4 c}}, {{d, 2 d}, {3 d, 4 d}}}}
 * </pre>
 *
 * <p>
 * Outer of multiple lists:
 *
 * <pre>
 * &gt;&gt; Outer(f, {a, b}, {x, y, z}, {1, 2})
 * {{{f(a, x, 1), f(a, x, 2)}, {f(a, y, 1), f(a, y, 2)}, {f(a, z, 1), f(a, z, 2)}}, {{f(b, x, 1), f(b, x, 2)}, {f(b, y, 1), f(b, y, 2)}, {f(b, z, 1), f(b, z, 2)}}}
 * </pre>
 *
 * <p>
 * Arrays can be ragged:
 *
 * <pre>
 * &gt;&gt; Outer(Times, {{1, 2}}, {{a, b}, {c, d, e}})
 * {{{{a, b}, {c, d, e}}, {{2 a, 2 b}, {2 c, 2 d, 2 e}}}}
 * </pre>
 *
 * <p>
 * Word combinations:
 *
 * <pre>
 * &gt;&gt; Outer(StringJoin, {"", "re", "un"}, {"cover", "draw", "wind"}, {"", "ing", "s"})
 * {{{"cover", "covering", "covers"}, {"draw", "drawing", "draws"}, {"wind", "winding", "winds"}}, {{"recover", "recovering", "recovers"}, {"redraw", "redrawing", "redraws"}, {"rewind", "rewinding", "rewinds"}}, {{"uncover", "uncovering", "uncovers"}, {"undraw", "undrawing", "undraws"}, {"unwind", "unwinding", "unwinds"}}}
 * </pre>
 *
 * <p>
 * Compositions of trigonometric functions:
 *
 * <pre>
 * &gt;&gt; trigs = Outer(Composition, {Sin, Cos, Tan}, {ArcSin, ArcCos, ArcTan})
 * {{Composition(Sin, ArcSin), Composition(Sin, ArcCos), Composition(Sin, ArcTan)}, {Composition(Cos, ArcSin), Composition(Cos, ArcCos), Composition(Cos, ArcTan)}, {Composition(Tan, ArcSin), Composition(Tan, ArcCos), Composition(Tan, ArcTan)}}
 * </pre>
 *
 * <p>
 * Evaluate at <code>0</code>:
 *
 * <pre>
 * &gt;&gt; Map(#(0) &amp;, trigs, {2})
 * {{0, 1, 0}, {1, 0, 1}, {0, ComplexInfinity, 0}}
 * </pre>
 */
public class Outer extends AbstractFunctionEvaluator {

  private static class OuterAlgorithm {
    final IAST ast;
    final IExpr f;
    final IExpr head;
    /** the position after the last list argument */
    final int end;
    /** the deepest level of each list whose parts are combined */
    final int[] levels;

    public OuterAlgorithm(final IAST ast, final IExpr head, int end, int[] levels) {
      this.ast = ast;
      this.f = ast.arg1();
      this.head = head;
      this.end = end;
      this.levels = levels;
    }

    private IAST outer(int astPosition, IExpr expr, IASTAppendable current, int level) {
      if (expr.isAST() && head.equals(expr.head()) && level < levels[astPosition - 3]) {
        IAST list = (IAST) expr;
        int size = list.size();
        return F.mapRange(head, 1, size,
            i -> outer(astPosition, list.get(i).normal(false), current, level + 1));
      }

      if (end > astPosition) {
        try {
          current.append(expr);
          return outer(astPosition + 1, ast.get(astPosition).normal(false), current, 0);
        } finally {
          current.remove(current.argSize());
        }
      } else {
        IASTAppendable result = F.ast(f);
        result.appendArgs(current);
        result.append(expr);
        return result;
      }
    }
  }

  public Outer() {}

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr head = null;
    IExpr f = ast.arg1();
    IExpr arg2 = ast.arg2();
    if (arg2.isSparseArray()) {
      head = S.SparseArray;
    } else if (isList(arg2)) {
      head = arg2.head();
    } else {
      // Nonatomic expression expected at position `1` in `2`.
      return Errors.printPositionMessage(S.Outer, "normal", ast, 2, engine);
    }
    // Outer(f, list1, list2, ..., n) or Outer(f, list1, list2, ..., n1, n2, ...): everything from
    // the first atom on is a level, and the parts at level n of a list are the elements which are
    // combined
    int end = 3;
    while (end < ast.size() && isList(ast.get(end))) {
      if (ast.get(end).isSparseArray()) {
        head = S.SparseArray;
      }
      end++;
    }
    int listCount = end - 2;
    int levelCount = ast.size() - end;
    int[] levels = new int[listCount];
    // a list without a level of its own is taken apart completely, levels without a list are
    // ignored
    Arrays.fill(levels, Integer.MAX_VALUE);
    boolean limited = false;
    for (int i = end; i < ast.size(); i++) {
      IExpr level = ast.get(i);
      int n = level.isInfinity() ? Integer.MAX_VALUE
          : level.isInteger() ? level.toIntDefault() : -1;
      if (n <= 0) {
        // Positive machine-sized integer or Infinity expected at position `1` in `2`.
        return Errors.printPositionMessage(S.Outer, "ipnfm", ast, i, engine);
      }
      limited |= n != Integer.MAX_VALUE;
      if (levelCount == 1) {
        Arrays.fill(levels, n);
      } else if (i - end < listCount) {
        levels[i - end] = n;
      }
    }
    if (head == S.SparseArray && f == S.Times && !limited) {
      SparseArrayExpr[] arrays = sparseArrays(ast, end);
      if (arrays != null) {
        SparseArrayExpr result = arrays[0];
        for (int i = 1; i < arrays.length; i++) {
          result = sparseProduct(result, arrays[i], engine);
        }
        return result;
      }
    }
    OuterAlgorithm algorithm =
        new OuterAlgorithm(ast, head == S.SparseArray ? S.List : head, end, levels);
    return algorithm.outer(3, arg2.normal(false), F.ListAlloc(ast.argSize()), 0);
  }

  /**
   * The arrays from position 2 up to <code>end</code> (exclusive) as sparse arrays.
   *
   * @return <code>null</code> if an argument isn't a full array, like a ragged or an empty list
   */
  private static SparseArrayExpr[] sparseArrays(IAST ast, int end) {
    SparseArrayExpr[] result = new SparseArrayExpr[end - 2];
    for (int i = 2; i < end; i++) {
      IExpr arg = ast.get(i);
      if (!(arg instanceof SparseArrayExpr)) {
        IExpr list = arg.normal(false);
        if (!list.isList()) {
          return null;
        }
        int[] dimension = LinearAlgebraUtil.dimensions((IAST) list, S.List).toIntArray();
        if (!isFullArray(list, dimension, 0)) {
          return null;
        }
        arg = SparseArrayExpr.newDenseList((IAST) list, F.C0);
        if (arg == null) {
          return null;
        }
      }
      result[i - 2] = (SparseArrayExpr) arg;
    }
    return result;
  }

  /** Test if <code>expr</code> is an array of the <code>dimension</code>, without a list inside. */
  private static boolean isFullArray(IExpr expr, int[] dimension, int level) {
    if (level == dimension.length) {
      return level > 0 && !expr.isList();
    }
    return expr.isList() && expr.argSize() == dimension[level] && dimension[level] > 0
        && ((IAST) expr).forAll(x -> isFullArray(x, dimension, level + 1));
  }

  /**
   * The outer product of two sparse arrays. Its default value is the product of the default values;
   * an element which is not stored in one of the arrays counts with the default value there.
   */
  private static SparseArrayExpr sparseProduct(SparseArrayExpr a, SparseArrayExpr b,
      EvalEngine engine) {
    final IExpr defaultA = a.getDefaultValue();
    final IExpr defaultB = b.getDefaultValue();
    final IExpr defaultValue = engine.evaluate(F.Times(defaultA, defaultB));
    final Trie<int[], IExpr> result = Config.TRIE_INT2EXPR_BUILDER.build();
    for (TrieNode<int[], IExpr> entry : a.toData().nodeSet()) {
      for (TrieNode<int[], IExpr> other : b.toData().nodeSet()) {
        putProduct(result, entry.getKey(), entry.getValue(), other.getKey(), other.getValue(),
            defaultValue, engine);
      }
      engine.checkTimeLimit();
    }
    if (!defaultA.isZero()) {
      forEachNotStored(a, key -> {
        for (TrieNode<int[], IExpr> other : b.toData().nodeSet()) {
          putProduct(result, key, defaultA, other.getKey(), other.getValue(), defaultValue,
              engine);
        }
        engine.checkTimeLimit();
      });
    }
    if (!defaultB.isZero()) {
      forEachNotStored(b, key -> {
        for (TrieNode<int[], IExpr> entry : a.toData().nodeSet()) {
          putProduct(result, entry.getKey(), entry.getValue(), key, defaultB, defaultValue, engine);
        }
        engine.checkTimeLimit();
      });
    }
    return new SparseArrayExpr(result, concat(a.getDimension(), b.getDimension()), defaultValue,
        false);
  }

  private static void putProduct(Trie<int[], IExpr> result, int[] keyA, IExpr valueA, int[] keyB,
      IExpr valueB, IExpr defaultValue, EvalEngine engine) {
    IExpr value = engine.evaluate(F.Times(valueA, valueB));
    if (!value.equals(defaultValue)) {
      result.put(concat(keyA, keyB), value);
    }
  }

  private static int[] concat(int[] a, int[] b) {
    int[] result = Arrays.copyOf(a, a.length + b.length);
    System.arraycopy(b, 0, result, a.length, b.length);
    return result;
  }

  /** Call <code>consumer</code> with every position of <code>array</code> which isn't stored. */
  private static void forEachNotStored(SparseArrayExpr array, Consumer<int[]> consumer) {
    final int[] dimension = array.getDimension();
    final int[] key = new int[dimension.length];
    Arrays.fill(key, 1);
    int k = 0;
    while (k >= 0) {
      if (array.toData().get(key) == null) {
        consumer.accept(key.clone());
      }
      k = dimension.length - 1;
      while (k >= 0 && ++key[k] > dimension[k]) {
        key[k--] = 1;
      }
    }
  }

  /** The arguments up to the first atom or <code>Infinity</code> are the lists of Outer. */
  private static boolean isList(IExpr arg) {
    return arg.isSparseArray() || (arg.isAST() && !arg.isInfinity());
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return IFunctionEvaluator.ARGS_2_INFINITY;
  }
}
