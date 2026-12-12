package org.matheclipse.graphtheory.reflection;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.eval.GraphView;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>TuttePolynomial(g, {x, y})</code> - the Tutte polynomial of the graph in <code>x</code> and
 * <code>y</code>; <code>TuttePolynomial(g)</code> - the polynomial as a function of the formal
 * symbols <code>\[FormalX]</code> and <code>\[FormalY]</code>. The edge directions are ignored.
 *
 * <p>
 * Deletion and contraction: a self-loop gives <code>y T(g - e)</code>, a bridge <code>x T(g / e)
 * </code>, any other edge <code>T(g - e) + T(g / e)</code>, and a graph without edges
 * <code>1</code>. Contracting an edge may create multiple edges and self-loops.
 */
public class TuttePolynomial extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    GraphExpr<?> gex = GraphConstruct.toGraph(ast.arg1());
    if (gex == null) {
      return F.NIL;
    }
    IExpr x = S.x;
    IExpr y = S.y;
    if (ast.isAST2()) {
      if (!ast.arg2().isList2()) {
        return F.NIL;
      }
      x = ast.arg2().first();
      y = ast.arg2().second();
    }
    GraphView view = GraphView.of(gex.toData());
    int[][] edges = new int[view.m][];
    for (int e = 0; e < view.m; e++) {
      edges[e] = new int[] {view.source[e], view.target[e]};
    }
    Map<String, Map<Long, BigInteger>> memo = new HashMap<String, Map<Long, BigInteger>>();
    Map<Long, BigInteger> polynomial = tutte(edges, memo, engine);
    IASTAppendable sum = F.PlusAlloc(polynomial.size());
    for (Map.Entry<Long, BigInteger> term : new TreeMap<Long, BigInteger>(polynomial).entrySet()) {
      long key = term.getKey();
      long i = key >>> 32;
      long j = key & 0xFFFFFFFFL;
      // no factor x^0 or y^0, which would be 0^0 for x == 0 or y == 0
      IASTAppendable product = F.TimesAlloc(3);
      product.append(F.ZZ(term.getValue()));
      if (i > 0) {
        product.append(F.Power(x, F.ZZ(i)));
      }
      if (j > 0) {
        product.append(F.Power(y, F.ZZ(j)));
      }
      sum.append(product.oneIdentity1());
    }
    IExpr result = sum.oneIdentity0();
    if (ast.isAST1()) {
      return F.Function(F.List(S.x, S.y), engine.evaluate(F.Expand(result)));
    }
    return engine.evaluate(x.isNumber() && y.isNumber() ? result : F.Expand(result));
  }

  /**
   * The Tutte polynomial of the multigraph with these edges, as a map from
   * <code>(i << 32) | j</code> to the coefficient of <code>x^i y^j</code>.
   */
  private static Map<Long, BigInteger> tutte(int[][] edges, Map<String, Map<Long, BigInteger>> memo,
      EvalEngine engine) {
    if (edges.length == 0) {
      Map<Long, BigInteger> one = new HashMap<Long, BigInteger>();
      one.put(0L, BigInteger.ONE);
      return one;
    }
    String key = canonicalKey(edges);
    Map<Long, BigInteger> cached = memo.get(key);
    if (cached != null) {
      return cached;
    }
    engine.checkTimeLimit();
    int[] edge = edges[0];
    int[][] rest = Arrays.copyOfRange(edges, 1, edges.length);
    Map<Long, BigInteger> result;
    if (edge[0] == edge[1]) {
      result = shift(tutte(rest, memo, engine), 0, 1);
    } else if (!connects(rest, edge[0], edge[1])) {
      result = shift(tutte(contract(rest, edge[0], edge[1]), memo, engine), 1, 0);
    } else {
      result = new HashMap<Long, BigInteger>(tutte(rest, memo, engine));
      for (Map.Entry<Long, BigInteger> term : tutte(contract(rest, edge[0], edge[1]), memo,
          engine).entrySet()) {
        result.merge(term.getKey(), term.getValue(), BigInteger::add);
      }
    }
    memo.put(key, result);
    return result;
  }

  /** The polynomial multiplied by <code>x^i y^j</code>. */
  private static Map<Long, BigInteger> shift(Map<Long, BigInteger> polynomial, int i, int j) {
    Map<Long, BigInteger> result = new HashMap<Long, BigInteger>();
    long offset = ((long) i << 32) + j;
    for (Map.Entry<Long, BigInteger> term : polynomial.entrySet()) {
      result.put(term.getKey() + offset, term.getValue());
    }
    return result;
  }

  /** The edges with vertex <code>b</code> merged into vertex <code>a</code>. */
  private static int[][] contract(int[][] edges, int a, int b) {
    int[][] result = new int[edges.length][];
    for (int i = 0; i < edges.length; i++) {
      int u = edges[i][0] == b ? a : edges[i][0];
      int v = edges[i][1] == b ? a : edges[i][1];
      result[i] = new int[] {u, v};
    }
    return result;
  }

  /** Whether the edges join the vertices <code>a</code> and <code>b</code>. */
  private static boolean connects(int[][] edges, int a, int b) {
    Map<Integer, java.util.List<Integer>> adjacency = new HashMap<Integer, java.util.List<Integer>>();
    for (int[] edge : edges) {
      adjacency.computeIfAbsent(edge[0], k -> new java.util.ArrayList<Integer>()).add(edge[1]);
      adjacency.computeIfAbsent(edge[1], k -> new java.util.ArrayList<Integer>()).add(edge[0]);
    }
    java.util.Set<Integer> seen = new java.util.HashSet<Integer>();
    ArrayDeque<Integer> queue = new ArrayDeque<Integer>();
    queue.add(a);
    seen.add(a);
    while (!queue.isEmpty()) {
      int u = queue.poll();
      if (u == b) {
        return true;
      }
      for (int w : adjacency.getOrDefault(u, java.util.Collections.emptyList())) {
        if (seen.add(w)) {
          queue.add(w);
        }
      }
    }
    return false;
  }

  /**
   * A key for the multigraph: its edges with the ends in ascending order, the vertices renumbered
   * in the order they appear. Graphs with equal keys are equal up to the vertex names.
   */
  private static String canonicalKey(int[][] edges) {
    Map<Integer, Integer> number = new HashMap<Integer, Integer>();
    StringBuilder buf = new StringBuilder();
    for (int[] edge : edges) {
      int u = number.computeIfAbsent(edge[0], k -> number.size());
      int v = number.computeIfAbsent(edge[1], k -> number.size());
      buf.append(Math.min(u, v)).append(',').append(Math.max(u, v)).append(';');
    }
    return buf.toString();
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }
}
