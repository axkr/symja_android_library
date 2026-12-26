package org.matheclipse.graphtheory.reflection;

import org.matheclipse.core.basic.Config;
import org.jgrapht.Graph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultUndirectedGraph;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.graphtheory.expression.data.ExprEdge;
import org.matheclipse.graphtheory.expression.data.GraphExpr;
import org.matheclipse.graphtheory.expression.data.IExprEdge;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ITensorAccess;

/**
 * Implements AdjacencyGraph.
 * <p>
 * AdjacencyGraph[m] AdjacencyGraph[{v1, v2, ...}, m]
 */
public class AdjacencyGraph extends AbstractFunctionEvaluator {

  @Override
  public IExpr evaluate(final IAST ast, final EvalEngine engine) {
    IExpr arg1 = ast.arg1();
    IExpr arg2 = null;
    ITensorAccess matrix = null;
    IAST vertices = null;

    // the matrix, or the vertices and the matrix; options follow
    int positional = 0;
    while (positional < ast.argSize() && !ast.get(positional + 1).isRuleAST()) {
      positional++;
    }
    if (positional < 1 || positional > 2) {
      return F.NIL;
    }
    for (int i = positional + 1; i <= ast.argSize(); i++) {
      if (!ast.get(i).isRuleAST()) {
        return F.NIL;
      }
    }
    if (positional == 1 && arg1.isEmptyList()) {
      return F.Graph(F.CEmptyList, F.CEmptyList);
    }
    int[] dimension = positional == 2 ? ast.arg2().isMatrix() : arg1.isMatrix();
    if (dimension == null || dimension[0] != dimension[1]) {
      return F.NIL;
    }
    if (positional == 1) {
      // Case: AdjacencyGraph(matrix)
      matrix = (ITensorAccess) arg1;
    } else if (positional == 2) {
      // Case: AdjacencyGraph[{v1, ...}, matrix]
      if (!arg1.isList()) {
        return F.NIL;
      }
      vertices = (IAST) arg1;
      matrix = (ITensorAccess) ast.arg2();
      arg2 = ast.arg2();
    } else {
      // Invalid arguments for this implementation
      return F.NIL;
    }

    // Validate Matrix Dimensions
    int rows = matrix.argSize();
    if (rows == 0) {
      return F.Graph(F.List(), F.List()); // Empty graph
    }

    // Determine Vertices
    if (vertices == null) {
      // Auto-generate vertices 1..n
      IASTAppendable vList = F.ListAlloc(rows);
      for (int i = 1; i <= rows; i++) {
        vList.append(F.ZZ(i));
      }
      vertices = vList;
    } else {
      if (vertices.size() - 1 != rows) {
        // Vertex count mismatch
        return F.NIL;
      }
    }

    // Parse Options and Determine Directionality
    Boolean directedOption = null;
    int optStartIndex = (arg2 != null) ? 3 : 2;

    for (int i = optStartIndex; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isRuleAST()) {
        if (((IAST) arg).arg1() == S.DirectedEdges) {
          // DirectedEdges -> ...
          IExpr val = ((IAST) arg).arg2();
          if (val.isFalse()) {
            directedOption = Boolean.FALSE;
          } else if (val.isTrue()) {
            directedOption = Boolean.TRUE;
          }
        }
      }
    }

    boolean directed;
    if (directedOption != null) {
      directed = directedOption;
    } else {
      // If not specified, default is undirected if matrix is symmetric, else directed
      boolean isSymmetric = true;
      for (int i = 1; i <= rows; i++) {
        for (int j = i + 1; j <= rows; j++) {
          IExpr valIJ = matrix.getIndex(i, j);
          IExpr valJI = matrix.getIndex(j, i);
          if (!valIJ.equals(valJI)) {
            isSymmetric = false;
            break;
          }
        }
        if (!isSymmetric) {
          break;
        }
      }
      directed = !isSymmetric;
    }

    if (hasParallelEdges(matrix, rows)) {
      IASTAppendable edges = F.ListAlloc(rows);
      for (int i = 1; i <= rows; i++) {
        for (int j = directed ? 1 : i; j <= rows; j++) {
          int count = matrix.getIndex(i, j).toIntDefault();
          if (count < 0 || edges.argSize() + (long) count > Config.MAX_AST_SIZE) {
            return F.NIL;
          }
          IExpr edge = directed ? F.DirectedEdge(vertices.get(i), vertices.get(j))
              : F.UndirectedEdge(vertices.get(i), vertices.get(j));
          for (int k = 0; k < count; k++) {
            edges.append(edge);
          }
        }
      }
      return F.Graph(vertices, edges);
    }

    // Use JGraphT directly to construct the graph data
    Graph<IExpr, IExprEdge> graph;
    if (directed) {
      graph = new DefaultDirectedGraph<>(ExprEdge.class);
    } else {
      graph = new DefaultUndirectedGraph<>(ExprEdge.class);
    }

    // Add Vertices
    // Cache them in an array for fast index access during edge creation
    IExpr[] vArray = new IExpr[rows];
    for (int i = 1; i <= rows; i++) {
      IExpr v = vertices.get(i);
      vArray[i - 1] = v;
      graph.addVertex(v);
    }

    // Add Edges based on Matrix
    // m[[i, j]] == 1 means edge i -> j
    for (int i = 1; i <= rows; i++) {
      // IAST row = (IAST) matrix.get(i);
      for (int j = 1; j <= rows; j++) {
        // IExpr cell = row.get(j);

        if (!matrix.getIndex(i, j).isZero()) {
          IExpr source = vArray[i - 1];
          IExpr target = vArray[j - 1];

          if (directed) {
            graph.addEdge(source, target);
          } else {
            // For undirected, only add if i <= j to avoid duplicates.
            // If the matrix was symmetric, this covers all edges.
            // If asymmetric but forced undirected, we take the upper triangular (simplification)
            // or we relies on JGraphT to ignore duplicates if we removed the 'if'.
            // Keeping existing logic for now.
            if (i <= j) {
              graph.addEdge(source, target);
            }
          }
        }
      }
    }

    return GraphExpr.newInstance(graph, true);
  }

  /** Whether an entry of the matrix is an integer greater than 1, the number of edges. */
  private static boolean hasParallelEdges(ITensorAccess matrix, int rows) {
    boolean parallel = false;
    for (int i = 1; i <= rows; i++) {
      for (int j = 1; j <= rows; j++) {
        int count = matrix.getIndex(i, j).toIntDefault();
        if (count < 0) {
          return false;
        }
        parallel |= count > 1;
      }
    }
    return parallel;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_1_INFINITY;
  }

}
