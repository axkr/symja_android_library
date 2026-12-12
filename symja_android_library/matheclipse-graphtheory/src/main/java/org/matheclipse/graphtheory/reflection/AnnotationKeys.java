package org.matheclipse.graphtheory.reflection;

import java.util.Collections;
import java.util.TreeSet;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.graphtheory.expression.data.GraphExpr;

/**
 * <code>AnnotationKeys(g)</code> - the names of the annotations of the graph: the display
 * annotations every graph has and those set for the whole graph, not by rules for single items;
 * <code>AnnotationKeys({g, item})</code> - the display annotations of a vertex or an edge and the
 * names of the annotations which give <code>item</code> a value. <code>PropertyList</code> gives
 * the same names.
 */
public class AnnotationKeys extends AbstractFunctionEvaluator {

  /** The annotations every vertex has. */
  private static final IExpr[] VERTEX_KEYS = {S.VertexCoordinates, S.VertexShape,
      S.VertexShapeFunction, S.VertexSize, S.VertexStyle};

  /** The annotations every edge has. */
  private static final IExpr[] EDGE_KEYS = {S.EdgeShapeFunction, S.EdgeStyle};

  /** The annotations of the whole graph. */
  private static final IExpr[] GRAPH_KEYS =
      {S.GraphHighlight, S.GraphHighlightStyle, S.GraphLayout, S.GraphStyle};

  @Override
  public IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    if (arg1 instanceof GraphExpr) {
      GraphExpr<?> gex = (GraphExpr<?>) arg1;
      TreeSet<IExpr> names = new TreeSet<IExpr>();
      Collections.addAll(names, VERTEX_KEYS);
      Collections.addAll(names, EDGE_KEYS);
      Collections.addAll(names, GRAPH_KEYS);
      for (IExpr option : gex.options()) {
        if (option.isRuleAST() && !isItemRules(option.second())) {
          names.add(option.first());
        }
      }
      if (gex.isWeightedGraph()) {
        names.add(S.EdgeWeight);
      }
      return F.mapSet(names, x -> x);
    }
    if (!arg1.isList2() || !(arg1.first() instanceof GraphExpr)) {
      return F.NIL;
    }
    GraphExpr<?> gex = (GraphExpr<?>) arg1.first();
    IExpr item = arg1.second();
    boolean vertex = gex.toData().containsVertex(item);
    if (!vertex && !item.isEdge()) {
      return F.NIL;
    }
    TreeSet<IExpr> names = new TreeSet<IExpr>();
    for (IExpr option : gex.options()) {
      if (option.isRuleAST()) {
        names.add(option.first());
      }
    }
    if (!vertex && gex.isWeightedGraph()) {
      names.add(S.EdgeWeight);
    }
    names.removeIf(
        name -> engine.evaluate(F.binaryAST2(S.AnnotationValue, arg1, name)) == S.$Failed);
    Collections.addAll(names, vertex ? VERTEX_KEYS : EDGE_KEYS);
    return F.mapSet(names, x -> x);
  }

  /** Whether an option value gives values to single vertices or edges by rules. */
  private static boolean isItemRules(IExpr value) {
    if (value.isRuleAST()) {
      return true;
    }
    return value.isList() && value.argSize() > 0 && ((IAST) value).forAll(x -> x.isRuleAST());
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_1;
  }
}
