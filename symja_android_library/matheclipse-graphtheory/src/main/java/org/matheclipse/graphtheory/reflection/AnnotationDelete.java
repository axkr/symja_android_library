package org.matheclipse.graphtheory.reflection;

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
 * <code>AnnotationDelete(g)</code> - the graph without its annotations;
 * <code>AnnotationDelete(g, name)</code> or <code>AnnotationDelete(g, {name1, ...})</code> without
 * these annotations; <code>AnnotationDelete({g, item}, ...)</code> without the values these
 * annotations give the vertex or edge <code>item</code>. A weight given for every vertex or edge in
 * order becomes <code>1</code> for the item.
 */
public class AnnotationDelete extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    IAST names = F.NIL;
    if (ast.isAST2()) {
      names = ast.arg2().isList() ? (IAST) ast.arg2() : F.list(ast.arg2());
    }
    if (arg1 instanceof GraphExpr) {
      return deleteAnnotations((GraphExpr<?>) arg1, names, engine);
    }
    if (arg1.isList2() && arg1.first() instanceof GraphExpr) {
      return deleteItemAnnotations((GraphExpr<?>) arg1.first(), arg1.second(), names, engine);
    }
    return F.NIL;
  }

  /** The graph without the annotations <code>names</code>, without all for {@link F#NIL}. */
  private static IExpr deleteAnnotations(GraphExpr<?> gex, IAST names, EvalEngine engine) {
    Graph<IExpr, ?> graph = gex.toData();
    IASTAppendable options = F.ListAlloc();
    if (names.isPresent()) {
      for (IExpr option : GraphConstruct.optionsWithoutEdgeWeight(gex)) {
        if (!option.isRuleAST() || !names.contains(option.first())) {
          options.append(option);
        }
      }
    }
    IAST weights = GraphExpr.edgesToIExpr(graph)[1];
    if (weights.isPresent() && names.isPresent() && !names.contains(S.EdgeWeight)) {
      options.append(F.Rule(S.EdgeWeight, weights));
    }
    return GraphConstruct.graph(GraphExpr.vertexToIExpr(graph), GraphExpr.edgesToIExpr(graph)[0],
        options, engine);
  }

  /**
   * The graph without the values the annotations <code>names</code> give the vertex or edge
   * <code>item</code>, without the values of all its annotations for {@link F#NIL}.
   */
  private static @AllowNIL IExpr deleteItemAnnotations(GraphExpr<?> gex, IExpr item, IAST names,
      EvalEngine engine) {
    Graph<IExpr, ?> graph = gex.toData();
    IAST vertices = GraphExpr.vertexToIExpr(graph);
    IASTAppendable[] edgeData = GraphExpr.edgesToIExpr(graph);
    IAST edges = edgeData[0];
    int position;
    int count;
    if (graph.containsVertex(item)) {
      position = vertices.indexOf(item);
      count = vertices.argSize();
    } else if (item.isEdge()) {
      position = edges.indexOf(x -> sameEdge(x, item));
      count = edges.argSize();
    } else {
      return F.NIL;
    }
    if (position <= 0) {
      return F.NIL;
    }
    IASTAppendable options = F.ListAlloc();
    for (IExpr option : GraphConstruct.optionsWithoutEdgeWeight(gex)) {
      if (!option.isRuleAST() || (names.isPresent() && !names.contains(option.first()))) {
        options.append(option);
        continue;
      }
      IExpr value = itemValueDeleted(option.first(), option.second(), item, position, count);
      if (value.isPresent()) {
        options.append(F.Rule(option.first(), value));
      }
    }
    IAST weights = edgeData[1];
    if (weights.isPresent()) {
      if (!graph.containsVertex(item) && (names.isNIL() || names.contains(S.EdgeWeight))) {
        weights = weights.setAtCopy(position, F.C1);
      }
      options.append(F.Rule(S.EdgeWeight, weights));
    }
    return GraphConstruct.graph(vertices, edges, options, engine);
  }

  /**
   * The value of the annotation <code>name</code> without its value for the item.
   *
   * @return {@link F#NIL} if nothing remains
   */
  private static @AllowNIL IExpr itemValueDeleted(IExpr name, IExpr value, IExpr item,
      int position, int count) {
    if (value.isRuleAST()) {
      return matches(value.first(), item) ? F.NIL : value;
    }
    if (!value.isList()) {
      return value;
    }
    IAST list = (IAST) value;
    if (list.argSize() == count && list.forAll(x -> !x.isRuleAST())) {
      // a value for each vertex or edge in order
      IExpr neutral = name == S.EdgeWeight || name == S.VertexWeight ? F.C1 : S.Automatic;
      return list.setAtCopy(position, neutral);
    }
    IAST remaining = list.select(x -> !x.isRuleAST() || !matches(x.first(), item));
    return remaining.isEmpty() ? F.NIL : remaining;
  }

  /** Whether the key of an annotation rule stands for the vertex or edge <code>item</code>. */
  private static boolean matches(IExpr key, IExpr item) {
    return key.equals(item) || (key.isEdge() && item.isEdge() && sameEdge(key, item));
  }

  /** Whether the two edges join the same vertices; an undirected one in either direction. */
  private static boolean sameEdge(IExpr a, IExpr b) {
    if (!a.isEdge() || !b.isEdge()) {
      return false;
    }
    boolean directedA = a.isAST(S.DirectedEdge) || a.isRuleAST();
    boolean directedB = b.isAST(S.DirectedEdge) || b.isRuleAST();
    if (directedA != directedB) {
      return false;
    }
    if (a.first().equals(b.first()) && a.second().equals(b.second())) {
      return true;
    }
    return !directedA && a.first().equals(b.second()) && a.second().equals(b.first());
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_2;
  }
}
