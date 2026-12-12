package org.matheclipse.graphtheory.reflection;

import org.jgrapht.Graph;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.graphtheory.builtin.GraphFunctions;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>EdgeTags(g)</code> - the tags of the edges of the graph <code>g</code> in edge order. In a
 * graph with some tagged edges an edge without a tag gives <code>Null</code>; a graph without tags
 * gives <code>{}</code>. <code>EdgeTags({e1, e2, ...})</code> gives the tags of the graph with these
 * edges; <code>EdgeTags({})</code> gives <code>{}</code>.
 *
 * <p>
 * <code>EdgeTags(g, x)</code> prints the message <code>EdgeTags::inv</code> and stays unevaluated,
 * whether <code>x</code> is a vertex, an edge or something else.
 */
public class EdgeTags extends AbstractFunctionEvaluator {

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1.isEmptyList() && ast.isAST1()) {
      // no edges, no tags
      return F.CEmptyList;
    }
    if (arg1.isList() && arg1.argSize() > 0 && arg1.isListOfEdges() != null) {
      // a list of edges is the graph with these edges
      arg1 = engine.evaluate(F.unaryAST1(S.Graph, arg1));
    }
    GraphExpr<?> gex = GraphFunctions.getGraphExpr(arg1);
    if (gex == null) {
      return F.NIL;
    }
    if (ast.isAST2()) {
      // no second argument selects tags
      return Errors.printMessage(S.EdgeTags, "inv", F.list(ast, ast.arg2()), engine);
    }
    Graph<IExpr, ?> graph = gex.toData();
    if (!GraphExpr.hasTaggedEdges(graph)) {
      return F.CEmptyList;
    }
    IAST edges = GraphExpr.edgesToIExpr(graph)[0];
    IASTAppendable result = F.ListAlloc(edges.argSize());
    for (IExpr edge : edges) {
      result.append(GraphExpr.isTaggedEdge(edge) ? edge.getAt(3) : S.Null);
    }
    return result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }

  @Override
  public void setUp(final ISymbol newSymbol) {
    // EdgeTags::inv speaks of a vertex, unlike General::inv
    newSymbol.putMessage(IPatternMatcher.SET, "inv", F.stringx(Errors.template("invvtx")));
    super.setUp(newSymbol);
  }
}
