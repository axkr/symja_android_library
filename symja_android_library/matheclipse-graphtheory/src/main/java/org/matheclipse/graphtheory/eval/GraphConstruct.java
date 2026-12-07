package org.matheclipse.graphtheory.eval;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/** Helpers shared by the functions which build a graph or read the degrees of one. */
public final class GraphConstruct {

  /**
   * The graph <code>arg</code> is, or the graph of a list of edges.
   *
   * @return <code>null</code> for anything else
   */
  public static GraphExpr<?> toGraph(IExpr arg) {
    if (arg instanceof GraphExpr) {
      return (GraphExpr<?>) arg;
    }
    if (arg.isList() && arg.argSize() > 0 && arg.isListOfEdges() != null) {
      return GraphExpr.newInstance(arg);
    }
    return null;
  }

  /**
   * The graph with these vertices and edges; <code>options</code> are its options, an empty list
   * for none.
   *
   * @return the evaluated <code>Graph(...)</code>, {@link F#NIL} if it isn't a graph
   */
  public static @AllowNIL IExpr graph(IAST vertices, IAST edges, IAST options,
      EvalEngine engine) {
    IExpr result = options.argSize() == 0 ? engine.evaluate(F.Graph(vertices, edges))
        : engine.evaluate(F.Graph(vertices, edges, options));
    return result instanceof GraphExpr ? result : F.NIL;
  }

  /**
   * The options from position <code>from</code> of <code>ast</code> on; a list of rules counts as
   * its rules.
   *
   * @return {@link F#NIL} if an argument there isn't a rule or a list of rules
   */
  public static @AllowNIL IAST trailingOptions(IAST ast, int from) {
    IASTAppendable options = F.ListAlloc();
    for (int i = from; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST()) {
        options.append(arg);
      } else if (arg.isList() && ((IAST) arg).forAll(x -> x.isRuleAST())) {
        options.appendArgs((IAST) arg);
      } else {
        return F.NIL;
      }
    }
    return options;
  }

  /**
   * The arguments of <code>f(m, options...)</code> or <code>f({v1, v2, ...}, m, options...)</code>
   * for a matrix <code>m</code> with a row for each vertex; without a list of vertices they are
   * <code>1, 2, ...</code>.
   *
   * @return <code>{vertices, m, options}</code> or <code>null</code> if the arguments don't fit
   */
  public static IAST[] verticesMatrixOptions(IAST ast) {
    IAST vertices = F.NIL;
    IExpr matrix = ast.arg1();
    int optionStart = 2;
    if (ast.argSize() >= 2 && ast.arg2().isList() && ast.arg2().isMatrix() != null) {
      if (!ast.arg1().isList()) {
        return null;
      }
      vertices = (IAST) ast.arg1();
      matrix = ast.arg2();
      optionStart = 3;
    }
    int[] dimensions = matrix.isMatrix();
    IAST options = trailingOptions(ast, optionStart);
    if (dimensions == null || options.isNIL()) {
      return null;
    }
    if (vertices.isNIL()) {
      vertices = F.mapRange(1, dimensions[0] + 1, i -> F.ZZ(i));
    } else if (vertices.argSize() != dimensions[0]) {
      return null;
    }
    return new IAST[] {vertices, (IAST) matrix, options};
  }

  /**
   * The options of the graph without <code>EdgeWeight</code>; the weights of a weighted graph are
   * stored with its edges.
   */
  public static IASTAppendable optionsWithoutEdgeWeight(GraphExpr<?> gex) {
    IASTAppendable result = F.ListAlloc();
    for (IExpr option : gex.options()) {
      if (!option.isRuleAST() || option.first() != S.EdgeWeight) {
        result.append(option);
      }
    }
    return result;
  }

  /**
   * The degree of every vertex, the number of edges which meet it in either direction; a self-loop
   * counts twice.
   */
  public static int[] degrees(GraphView view) {
    int[] degree = new int[view.n];
    for (int e = 0; e < view.m; e++) {
      degree[view.source[e]]++;
      degree[view.target[e]]++;
    }
    return degree;
  }

  private GraphConstruct() {}
}
