package org.matheclipse.graphtheory.reflection;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.jgrapht.Graph;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.eval.GraphConstruct;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>EdgeTaggedGraph({e1, e2, ...})</code>, <code>EdgeTaggedGraph({v1, v2, ...}, {e1, e2, ...})</code>
 * - the graph whose edges all carry a tag: <code>DirectedEdge(u, v, tag)</code> or
 * <code>UndirectedEdge(u, v, tag)</code>. An edge written with a tag keeps it; the <code>k</code>-th
 * copy of an edge without a tag is tagged <code>k</code>, so parallel edges stay apart.
 *
 * <p>
 * <code>EdgeTaggedGraph(g)</code> tags the edges of the graph <code>g</code> in the same way; the
 * edge weights of a weighted graph stay with their edges. A list of tags after the edges or the
 * graph is no argument form: the call stays unevaluated.
 */
public class EdgeTaggedGraph extends AbstractFunctionEvaluator {

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IAST vertices = F.NIL;
    IAST edges;
    IASTAppendable options;
    int optionStart;
    if (ast.arg1() instanceof GraphExpr) {
      GraphExpr<?> gex = (GraphExpr<?>) ast.arg1();
      Graph<IExpr, ?> graph = gex.toData();
      vertices = GraphExpr.vertexToIExpr(graph);
      IASTAppendable[] edgeData = GraphExpr.edgesToIExpr(graph);
      edges = edgeData[0];
      options = gex.options().copyAppendable();
      if (edgeData[1].isPresent()
          && !options.exists(x -> x.isRuleAST() && x.first() == S.EdgeWeight)) {
        // the weights stay with their edges
        options.append(F.Rule(S.EdgeWeight, edgeData[1]));
      }
      optionStart = 2;
    } else if (ast.arg1().isList() && ast.arg1().isListOfEdges() != null) {
      edges = (IAST) ast.arg1();
      options = F.ListAlloc();
      optionStart = 2;
    } else if (ast.argSize() >= 2 && ast.arg1().isList() && ast.arg2().isList()
        && (ast.arg2().argSize() == 0 || ast.arg2().isListOfEdges() != null)) {
      vertices = (IAST) ast.arg1();
      edges = (IAST) ast.arg2();
      options = F.ListAlloc();
      optionStart = 3;
    } else {
      return F.NIL;
    }
    IAST trailing = GraphConstruct.trailingOptions(ast, optionStart);
    if (trailing.isNIL()) {
      return F.NIL;
    }
    options.appendArgs(trailing);
    IAST tagged = tagEdges(edges);
    if (tagged.isNIL()) {
      return F.NIL;
    }
    if (vertices.isNIL()) {
      vertices = verticesInOrder(tagged);
    }
    return GraphConstruct.graph(vertices, tagged, options, engine);
  }

  /**
   * The edges as <code>DirectedEdge(u, v, tag)</code> or <code>UndirectedEdge(u, v, tag)</code>.
   *
   * An edge with a tag keeps it, the copies of an edge without one are numbered.
   *
   * @return {@link F#NIL} if an entry is no edge
   */
  private static @AllowNIL IAST tagEdges(IAST edges) {
    IASTAppendable result = F.ListAlloc(edges.argSize());
    Map<IExpr, Integer> copies = new HashMap<IExpr, Integer>();
    for (int i = 1; i < edges.size(); i++) {
      IExpr edge = GraphExpr.unwrapEdge(edges.get(i));
      if (!edge.isAST() || edge.argSize() < 2 || edge.argSize() > 3) {
        return F.NIL;
      }
      boolean directed = edge.isAST(S.DirectedEdge) || edge.isRuleAST();
      IExpr u = edge.first();
      IExpr v = edge.second();
      IExpr tag;
      if (GraphExpr.isTaggedEdge(edge)) {
        tag = edge.getAt(3);
      } else {
        // an undirected edge is the same edge either way round
        IExpr key = directed || u.compareTo(v) <= 0 ? F.list(F.booleSymbol(directed), u, v)
            : F.list(F.booleSymbol(directed), v, u);
        int k = copies.merge(key, 1, Integer::sum);
        tag = F.ZZ(k);
      }
      result.append(F.ternaryAST3(directed ? S.DirectedEdge : S.UndirectedEdge, u, v, tag));
    }
    return result;
  }

  /** The end points of the edges in the order they first appear. */
  private static IAST verticesInOrder(IAST edges) {
    Set<IExpr> vertices = new LinkedHashSet<IExpr>();
    for (IExpr edge : edges) {
      vertices.add(edge.first());
      vertices.add(edge.second());
    }
    return F.mapSet(vertices, x -> x);
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }
}
