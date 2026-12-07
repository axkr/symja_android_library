package org.matheclipse.graphtheory.expression.data;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import org.apache.commons.lang3.Strings;
import org.jgrapht.Graph;
import org.jgrapht.GraphType;
import org.jgrapht.graph.AbstractBaseGraph;
import org.jgrapht.graph.DefaultDirectedGraph;
import org.jgrapht.graph.DefaultDirectedWeightedGraph;
import org.jgrapht.graph.DefaultUndirectedGraph;
import org.jgrapht.graph.DefaultUndirectedWeightedGraph;
import org.jgrapht.graph.DirectedPseudograph;
import org.jgrapht.graph.DirectedWeightedPseudograph;
import org.jgrapht.graph.Pseudograph;
import org.jgrapht.graph.WeightedPseudograph;
import org.jgrapht.graph.SimpleGraph;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalAttributes;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.GraphicsUtil;
import org.matheclipse.graphtheory.graphics.GraphGraphics;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.data.SparseArrayExpr;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.EdgeListType;
import org.matheclipse.core.interfaces.IGraphExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.parser.trie.Trie;


/**
 * Data wrapper around a JGraphT {@link Graph} whose vertices are {@link IExpr} instances.
 *
 * <p>
 * This class provides conversion utilities between JGraphT graphs and the project's expression
 * representations (IAST/IASTAppendable), and helpers to produce adjacency matrices in sparse array
 * form. The generic type parameter T denotes the edge
 * object type used by the underlying graph (typically {@code ExprEdge} or
 * {@code ExprWeightedEdge}).
 * </p>
 *
 * @param <T> the edge type used by the wrapped graph
 */
public class GraphExpr<T> extends DataExpr<Graph<IExpr, T>>
    implements Externalizable, IGraphExpr {
  /** The annotations whose single value is listed as a one-element list by {@link #options(boolean)}. */
  private static final Set<IExpr> WRAPPED_ANNOTATIONS = Set.of(S.VertexLabels,
      S.VertexSize, S.VertexStyle, S.VertexShape, S.VertexShapeFunction, S.VertexLabelStyle,
      S.EdgeStyle, S.EdgeLabels, S.EdgeLabelStyle, S.EdgeShapeFunction, S.GraphHighlightStyle);


  private static final long serialVersionUID = 6160043985328230156L;

  /**
   * Create a new JGraphT Graph instance from an IAST full form expression.
   * 
   * @param <T>
   * @param fullForm the IAST created from the {@link #fullForm()} method
   * @return a Graph instance
   * @see #fullForm()
   */
  public static <T> Graph<IExpr, T> createGraph(IAST fullForm) {
    IAST vertices = (IAST) fullForm.arg1();
    IExpr edgesArg = fullForm.arg2();
    IAST options = F.NIL;

    if (fullForm.isAST3() && fullForm.arg3().isList()) {
      options = (IAST) fullForm.arg3();
    }

    // the internal form {directed, undirected}, each side Null, a SparseArray adjacency matrix or
    // a list of 1-based index pairs - what a SparseArray cached or Compress restored graph carries
    if (isInternalEdges(edgesArg)) {
      return createGraph(vertices, edgesArg.first(), edgesArg.second(), options);
    }

    IAST edges = (IAST) edgesArg;
    IAST weights = F.NIL;
    boolean isWeighted = false;

    if (options.isList() && options.argSize() > 0 && options.arg1().isRuleAST()) {
      IAST rule = (IAST) options.arg1();
      if (rule.isRule(S.EdgeWeight)) {
        isWeighted = true;
        weights = (IAST) rule.arg2();
      }
    }

    EdgeListType edgeListType = edges.isListOfEdges();
    if (!isWeighted && edgeListType != null
        && (edges.exists(x -> isTaggedEdge(x)) || hasParallelEdges(edges))) {
      return (Graph<IExpr, T>) buildGraph(edgeListType, vertices, edges);
    }

    boolean isDirected = false;
    if (edges.argSize() > 0 && edges.arg1().isAST(S.DirectedEdge)) {
      isDirected = true;
    }

    final Graph<IExpr, T> graph;
    if (isWeighted) {
      graph = (Graph<IExpr, T>) newWeightedGraph(isDirected,
          edges.exists(x -> isTaggedEdge(x)) || hasParallelEdges(edges));
    } else {
      if (isDirected) {
        graph = (Graph<IExpr, T>) new org.jgrapht.graph.DefaultDirectedGraph<IExpr, ExprEdge>(
            ExprEdge.class);
      } else {
        graph =
            (Graph<IExpr, T>) new org.jgrapht.graph.SimpleGraph<IExpr, ExprEdge>(ExprEdge.class);
      }
    }

    for (int i = 1; i <= vertices.argSize(); i++) {
      graph.addVertex(vertices.get(i));
    }

    if (isWeighted) {
      Graph<IExpr, ExprWeightedEdge> weightedGraph = (Graph<IExpr, ExprWeightedEdge>) graph;
      for (int i = 1; i <= edges.argSize(); i++) {
        IAST edgeAST = (IAST) edges.get(i);
        IExpr weight = weights.get(i);
        setWeight(weightedGraph, addWeightedEdge(weightedGraph, edgeAST, i), F.eval(weight));
      }
    } else {
      Graph<IExpr, ExprEdge> unweightedGraph = (Graph<IExpr, ExprEdge>) graph;
      for (int i = 1; i <= edges.argSize(); i++) {
        IAST edgeAST = (IAST) edges.get(i);
        IExpr source = edgeAST.arg1();
        IExpr target = edgeAST.arg2();
        unweightedGraph.addEdge(source, target);
      }
    }
    return graph;
  }

  /**
   * Whether <code>edges</code> is the internal form <code>{directed, undirected}</code>: two sides
   * each <code>Null</code>, a <code>SparseArray</code> or a list of index pairs, not both
   * <code>Null</code>.
   */
  public static boolean isInternalEdges(IExpr edges) {
    return edges.isList2() && isEdgeSide(edges.first()) && isEdgeSide(edges.second())
        && !(edges.first() == S.Null && edges.second() == S.Null);
  }

  private static boolean isEdgeSide(IExpr side) {
    if (side == S.Null || side instanceof SparseArrayExpr) {
      return true;
    }
    if (!side.isList() || side.argSize() == 0) {
      return false;
    }
    return ((IAST) side).forAll(pair -> pair.isList2() && pair.first().isInteger()
        && pair.second().isInteger());
  }

  /**
   * Create a new JGraphT Graph instance from the internal form <code>{directed, undirected}</code>.
   * A graph with directed edges is directed; the adjacency matrix of the undirected side lists
   * every edge in both directions, and gives it once.
   *
   * @param vertices the list of graph vertices
   * @param directedSide <code>Null</code>, a <code>SparseArray</code> or a list of index pairs
   * @param undirectedSide likewise
   * @param options the graph options, or F.NIL
   * @return a Graph instance
   */
  public static <T> Graph<IExpr, T> createGraph(IAST vertices, IExpr directedSide,
      IExpr undirectedSide, IAST options) {
    boolean isWeighted = false;
    if (options.isList() && options.argSize() > 0 && options.arg1().isRuleAST()) {
      IAST rule = (IAST) options.arg1();
      if (rule.isRule(S.EdgeWeight)) {
        isWeighted = true;
      }
    }
    boolean directed = directedSide != S.Null;
    final Graph<IExpr, T> graph;
    if (isWeighted) {
      graph = directed
          ? (Graph<IExpr, T>) new org.jgrapht.graph.DefaultDirectedWeightedGraph<IExpr, ExprWeightedEdge>(
              ExprWeightedEdge.class)
          : (Graph<IExpr, T>) new org.jgrapht.graph.DefaultUndirectedWeightedGraph<IExpr, ExprWeightedEdge>(
              ExprWeightedEdge.class);
    } else {
      graph = directed
          ? (Graph<IExpr, T>) new org.jgrapht.graph.DefaultDirectedGraph<IExpr, ExprEdge>(
              ExprEdge.class)
          : (Graph<IExpr, T>) new org.jgrapht.graph.DefaultUndirectedGraph<IExpr, ExprEdge>(
              ExprEdge.class);
    }
    for (int i = 1; i <= vertices.argSize(); i++) {
      graph.addVertex(vertices.get(i));
    }
    addEdges(graph, vertices, directedSide, false, isWeighted);
    // in a mixed graph the undirected edges run both ways
    addEdges(graph, vertices, undirectedSide, !directed, isWeighted);
    if (directed && undirectedSide != S.Null) {
      addEdges(graph, vertices, transposed(undirectedSide), false, isWeighted);
    }
    return graph;
  }

  /** The index pairs of a side the other way round; a SparseArray is symmetric already. */
  private static IExpr transposed(IExpr side) {
    if (side.isList()) {
      return ((IAST) side).map(pair -> F.list(pair.second(), pair.first()), 1);
    }
    return S.Null;
  }

  /**
   * Add the edges of one side of the internal form.
   *
   * @param once whether a symmetric adjacency matrix gives each edge once, from its upper triangle
   */
  private static <T> void addEdges(Graph<IExpr, T> graph, IAST vertices, IExpr side,
      boolean once, boolean isWeighted) {
    if (side instanceof SparseArrayExpr) {
      org.matheclipse.parser.trie.Trie<int[], IExpr> trie = ((SparseArrayExpr) side).toData();
      for (org.matheclipse.parser.trie.TrieNode<int[], IExpr> entry : trie.nodeSet()) {
        int[] key = entry.getKey();
        // Symja sparse arrays are 1-based, aligning with IAST 1-based indexing
        if (key.length >= 2 && (!once || key[0] <= key[1])) {
          addEdge(graph, vertices, key[0], key[1], entry.getValue(), isWeighted);
        }
      }
    } else if (side.isList()) {
      for (IExpr pair : (IAST) side) {
        addEdge(graph, vertices, pair.first().toIntDefault(), pair.second().toIntDefault(), F.C1,
            isWeighted);
      }
    }
  }

  private static <T> void addEdge(Graph<IExpr, T> graph, IAST vertices, int row, int col,
      IExpr weight, boolean isWeighted) {
    if (row < 1 || row > vertices.argSize() || col < 1 || col > vertices.argSize()) {
      return;
    }
    IExpr source = vertices.get(row);
    IExpr target = vertices.get(col);
    if (isWeighted) {
      Graph<IExpr, ExprWeightedEdge> weightedGraph = (Graph<IExpr, ExprWeightedEdge>) graph;
      ExprWeightedEdge edge = weightedGraph.addEdge(source, target);
      if (edge != null) {
        setWeight(weightedGraph, edge, weight);
      }
    } else {
      ((Graph<IExpr, ExprEdge>) graph).addEdge(source, target);
    }
  }


  /**
   * Create an internal DataExpr Graph.
   *
   * @param arg1
   * @return
   */
  public static GraphExpr<ExprWeightedEdge> createWeightedGraph(final IAST vertices,
      final IAST arg1, final IAST edgeWeight) {
    if (arg1.size() != edgeWeight.size()) {
      return null;
    }
    Graph<IExpr, ExprWeightedEdge> g;
    EdgeListType t = arg1.isListOfEdges();
    if (t != null) {
      // tagged and parallel edges need a pseudograph
      g = newWeightedGraph(t == EdgeListType.DIRECTED,
          arg1.exists(e -> isTaggedEdge(unwrapEdge(e))) || hasParallelEdges(arg1));

      if (vertices.isPresent()) {
        for (int i = 1; i < vertices.size(); i++) {
          g.addVertex(vertices.get(i));
        }
      }
      IAST list = arg1;
      for (int i = 1; i < list.size(); i++) {
        IAST edge = (IAST) unwrapEdge(list.get(i));
        g.addVertex(edge.arg1());
        g.addVertex(edge.arg2());
        setWeight(g, addWeightedEdge(g, edge, i), edgeWeight.get(i));
      }

      return newInstance(g);
    }

    return null;
  }

  /**
   * Set the double weight JGraphT's algorithms use (if <code>weight</code> is numeric) and remember
   * the exact weight for display.
   *
   * @param graph the weighted graph
   * @param edge the new edge, or <code>null</code> if it wasn't added
   * @param weight the weight as given by the user
   */
  private static void setWeight(Graph<IExpr, ExprWeightedEdge> graph, ExprWeightedEdge edge,
      IExpr weight) {
    if (edge != null) {
      double edgeWeightValue = weight.evalfNaN();
      if (!Double.isNaN(edgeWeightValue)) {
        graph.setEdgeWeight(edge, edgeWeightValue);
      }
      edge.setExactWeight(weight);
    }
  }

  /**
   * A new weighted graph.
   *
   * @param directed whether the graph is directed
   * @param multi whether it has to keep tagged or parallel edges; then it is a pseudograph
   */
  private static Graph<IExpr, ExprWeightedEdge> newWeightedGraph(boolean directed,
      boolean multi) {
    if (multi) {
      return directed
          ? new DirectedWeightedPseudograph<IExpr, ExprWeightedEdge>(ExprWeightedEdge.class)
          : new WeightedPseudograph<IExpr, ExprWeightedEdge>(ExprWeightedEdge.class);
    }
    return directed
        ? new DefaultDirectedWeightedGraph<IExpr, ExprWeightedEdge>(ExprWeightedEdge.class)
        : new DefaultUndirectedWeightedGraph<IExpr, ExprWeightedEdge>(ExprWeightedEdge.class);
  }

  /**
   * Add the <code>k</code>-th edge of the edge list to a weighted graph. In a pseudograph the edge
   * gets the number <code>k</code>, which tells parallel edges apart, and its tag.
   *
   * @return the new edge, or <code>null</code> if it wasn't added
   */
  private static ExprWeightedEdge addWeightedEdge(Graph<IExpr, ExprWeightedEdge> graph, IAST edge,
      int k) {
    if (graph.getType().isAllowingMultipleEdges()) {
      ExprWeightedEdge result =
          new ExprWeightedEdge(k, isTaggedEdge(edge) ? edge.arg3() : null);
      return graph.addEdge(edge.arg1(), edge.arg2(), result) ? result : null;
    }
    return graph.addEdge(edge.arg1(), edge.arg2());
  }

  /** The tag of an edge of a JGraphT graph, or <code>null</code> if it has none. */
  public static IExpr edgeTag(Object edge) {
    if (edge instanceof ExprEdge) {
      return ((ExprEdge) edge).tag();
    }
    if (edge instanceof ExprWeightedEdge) {
      return ((ExprWeightedEdge) edge).tag();
    }
    return null;
  }

  /**
   * Convert the edges of a graph into a list of edges and weights representation.
   * 
   * @param graph
   */
  public static IASTAppendable[] edgesToIExpr(Graph<IExpr, ?> graph) {
    Set<Object> edgeSet = (Set<Object>) graph.edgeSet();
    IASTAppendable edges = F.ListAlloc(edgeSet.size());
    GraphType type = graph.getType();
    IASTAppendable weights = F.NIL;
    if (type.isWeighted()) {
      weights = F.ListAlloc(edgeSet.size());
    }
    for (Object edge : edgeSet) {
      edgeToIExpr(type, edge, edges, weights, edgeSet.size());
    }
    return new IASTAppendable[] {edges, weights};
  }

  public static IASTAppendable[] edgesToRules(Graph<IExpr, ?> graph) {
    Set<Object> edgeSet = (Set<Object>) graph.edgeSet();
    IASTAppendable edges = F.ListAlloc(edgeSet.size());
    IASTAppendable weights = null;
    // GraphType type = graph.getType();

    for (Object edge : edgeSet) {
      if (edge instanceof ExprWeightedEdge) {
        ExprWeightedEdge weightedEdge = (ExprWeightedEdge) edge;
        edges.append(F.Rule(weightedEdge.lhs(), weightedEdge.rhs()));
        if (weights == null) {
          weights = F.ListAlloc(edgeSet.size());
        }
        weights.append(weightedEdge.weightExpr());
      } else if (edge instanceof ExprEdge) {
        ExprEdge exprEdge = (ExprEdge) edge;
        edges.append(F.Rule(exprEdge.lhs(), exprEdge.rhs()));
      }
    }
    return new IASTAppendable[] {edges, weights};
  }

  public static void edgeToIExpr(GraphType type, Object edge, IASTAppendable edges,
      IASTAppendable weights, int size) {
    if (edge instanceof ExprWeightedEdge) {
      ExprWeightedEdge weightedEdge = (ExprWeightedEdge) edge;
      IBuiltInSymbol head = type.isDirected() ? S.DirectedEdge : S.UndirectedEdge;
      if (weightedEdge.tag() != null) {
        edges.append(
            F.ternaryAST3(head, weightedEdge.lhs(), weightedEdge.rhs(), weightedEdge.tag()));
      } else {
        edges.append(F.binaryAST2(head, weightedEdge.lhs(), weightedEdge.rhs()));
      }
      weights.append(weightedEdge.weightExpr());
    } else if (edge instanceof ExprEdge) {
      ExprEdge exprEdge = (ExprEdge) edge;
      // in a mixed graph the orientation is stored per edge, not per graph
      IBuiltInSymbol head =
          type.isDirected() && !exprEdge.isUndirected() ? S.DirectedEdge : S.UndirectedEdge;
      if (exprEdge.tag() != null) {
        edges.append(F.ternaryAST3(head, exprEdge.lhs(), exprEdge.rhs(), exprEdge.tag()));
      } else {
        edges.append(F.binaryAST2(head, exprEdge.lhs(), exprEdge.rhs()));
      }
    }
  }

  /**
   * Convert a graph into an {@link IAST} full form expression utilizing the SparseArray output
   * format.
   *
   * @param graph
   * @param sparseArrayFormat TODO
   */
  public static IAST fullForm(AbstractBaseGraph<IExpr, ?> graph, boolean sparseArrayFormat) {
    // an adjacency matrix can't keep the tags of the edges or tell parallel edges apart
    if (sparseArrayFormat && !hasTaggedEdges(graph) && !hasParallelEdges(graph)) {

      IASTAppendable vertexes = vertexToIExpr(graph);
      SparseArrayExpr sparseArray;

      if (graph.getType().isWeighted()) {
        sparseArray = (SparseArrayExpr) weightedGraphToWeightedAdjacencyMatrix(
            (Graph<IExpr, ExprWeightedEdge>) graph);
      } else {
        sparseArray = (SparseArrayExpr) graphToAdjacencyMatrix(graph);
      }

      IASTAppendable sparseAST = sparseArray.toCSRAST();

      // use `Pattern` instead of an explicit list of `1`s for unweighted graph edges
      if (!graph.getType().isWeighted()) {
        IASTAppendable csrData = (IASTAppendable) sparseAST.arg4();
        csrData.set(3, S.Pattern);
      }

      // {directed, undirected}, as in the reference implementation
      IAST edgesArg = graph.getType().isDirected() ? F.List(sparseAST, S.Null)
          : F.List(S.Null, sparseAST);

      IASTAppendable[] edgeData = edgesToIExpr(graph);
      if (edgeData[1].isNIL()) {
        return F.Graph(vertexes, edgesArg);
      }
      return F.Graph(vertexes, edgesArg, F.list(F.Rule(S.EdgeWeight, edgeData[1])));
    }
    IASTAppendable vertexes = vertexToIExpr(graph);
    IASTAppendable[] edgeData = edgesToIExpr(graph);
    if (edgeData[1].isNIL()) {
      return F.Graph(vertexes, edgeData[0]);
    }
    return F.Graph(vertexes, edgeData[0], F.list(F.Rule(S.EdgeWeight, edgeData[1])));
  }

  public static IExpr graphToAdjacencyMatrix(Graph<IExpr, ?> graph) {
    Set<IExpr> vertexSet = graph.vertexSet();
    int size = vertexSet.size();
    IdentityHashMap<IExpr, Integer> map = new IdentityHashMap<IExpr, Integer>();
    int indx = 1;
    for (IExpr expr : vertexSet) {
      map.put(expr, indx++);
    }

    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    GraphType type = graph.getType();
    java.util.Map<Long, Integer> multiplicity = new java.util.HashMap<Long, Integer>();
    for (Object edge : graph.edgeSet()) {
      IExprEdge exprEdge = (IExprEdge) edge;
      int from = map.get(exprEdge.lhs());
      int to = map.get(exprEdge.rhs());
      // parallel edges of a multigraph add up
      multiplicity.merge(((long) from << 32) | to, 1, Integer::sum);
      // an undirected edge of a mixed graph counts in both directions
      boolean undirected = !type.isDirected()
          || (exprEdge instanceof ExprEdge && ((ExprEdge) exprEdge).isUndirected());
      if (undirected && from != to) {
        multiplicity.merge(((long) to << 32) | from, 1, Integer::sum);
      }
    }
    for (java.util.Map.Entry<Long, Integer> entry : multiplicity.entrySet()) {
      long key = entry.getKey();
      trie.put(new int[] {(int) (key >>> 32), (int) key}, F.ZZ(entry.getValue()));
    }
    return new SparseArrayExpr(trie, new int[] {size, size}, F.C0, false);
  }

  /**
   * Index the graph vertices starting from <code>newIndex</code>.
   * 
   * @param graph
   * @param newIndex
   * @return <code>null</code> if the graph type is <code>null</code>.
   */
  public static Graph<IExpr, ? extends IExprEdge> createGraph(Graph<IExpr, ?> graph, int newIndex) {
    GraphType t = graph.getType();
    if (t == null) {
      return null;
    }
    HashMap<IExpr, IExpr> hashMap = new HashMap<IExpr, IExpr>();
    if (t.isWeighted()) {
      // keep the edge weights, the tags and the parallel edges
      final boolean multi = t.isAllowingMultipleEdges();
      Graph<IExpr, ExprWeightedEdge> weightedGraph = newWeightedGraph(t.isDirected(), multi);
      for (IExpr v : graph.vertexSet()) {
        IInteger indexExpr = F.ZZ(newIndex++);
        hashMap.put(v, indexExpr);
        weightedGraph.addVertex(indexExpr);
      }
      Graph<IExpr, ExprWeightedEdge> source = (Graph<IExpr, ExprWeightedEdge>) graph;
      int id = 1;
      for (ExprWeightedEdge e : source.edgeSet()) {
        IExpr lhs = hashMap.get(e.lhs());
        IExpr rhs = hashMap.get(e.rhs());
        ExprWeightedEdge edge;
        if (multi) {
          edge = new ExprWeightedEdge(id++, e.tag());
          if (!weightedGraph.addEdge(lhs, rhs, edge)) {
            edge = null;
          }
        } else {
          edge = weightedGraph.addEdge(lhs, rhs);
        }
        if (edge != null) {
          weightedGraph.setEdgeWeight(edge, source.getEdgeWeight(e));
          ExprWeightedEdge.copyExactWeight(e, edge);
        }
      }
      return weightedGraph;
    }
    final boolean mixed = isMixedGraph(graph);
    // tags and parallel edges need a pseudograph
    final boolean tagged = hasTaggedEdges(graph) || t.isAllowingMultipleEdges();
    Graph<IExpr, ExprEdge> resultGraph;
    if (mixed || (tagged && t.isDirected())) {
      resultGraph = new DirectedPseudograph<IExpr, ExprEdge>(ExprEdge.class);
    } else if (tagged) {
      resultGraph = new Pseudograph<IExpr, ExprEdge>(ExprEdge.class);
    } else if (t.isDirected()) {
      resultGraph = new DefaultDirectedGraph<IExpr, ExprEdge>(ExprEdge.class);
    } else {
      resultGraph = new DefaultUndirectedGraph<IExpr, ExprEdge>(ExprEdge.class);
    }

    for (IExpr v : graph.vertexSet()) {
      IInteger indexExpr = F.ZZ(newIndex++);
      hashMap.put(v, indexExpr);
      resultGraph.addVertex(indexExpr);
    }
    Set<? extends IExprEdge> edgeSet = (Set<? extends IExprEdge>) graph.edgeSet();
    int id = 1;
    for (IExprEdge e : edgeSet) {
      IExpr lhs = hashMap.get(e.lhs());
      IExpr rhs = hashMap.get(e.rhs());
      if (mixed || tagged) {
        // keep the undirected edges of a mixed graph and the tags
        ExprEdge edge = e instanceof ExprEdge ? (ExprEdge) e : null;
        resultGraph.addEdge(lhs, rhs, new ExprEdge(edge != null && edge.isUndirected(), id++,
            edge != null ? edge.tag() : null));
      } else {
        resultGraph.addEdge(lhs, rhs);
      }
    }
    return resultGraph;

  }

  /**
   * Be cautious with this method, no new internal IExpr object is created
   *
   * @param value
   */
  public static <T> GraphExpr<T> newInstance(final Graph<IExpr, T> value) {
    return new GraphExpr<T>(value);
  }

  public static <T> GraphExpr<T> newInstance(final Graph<IExpr, T> value,
      boolean sparseArrayFormat) {
    return new GraphExpr<T>(value, sparseArrayFormat);
  }

  public static <T> GraphExpr<T> newInstance(final Graph<IExpr, T> value, IASTAppendable options) {
    return new GraphExpr<T>(value, options);
  }

  public static <T> GraphExpr<T> newInstance(final Graph<IExpr, T> value, IASTAppendable options,
      String graphLayout) {
    boolean hasGraphLayout = false;
    for (int i = 1; i < options.size(); i++) {
      IExpr option = options.get(i);
      if (option.isRule(S.GraphLayout)) {
        hasGraphLayout = true;
        break;
      }
    }
    if (!hasGraphLayout) {
      options.append(F.Rule(S.GraphLayout, F.stringx(graphLayout)));
    }
    return newInstance(value, options);
  }

  /**
   * Remove a wrapper like <code>Labeled(...)</code>, <code>Annotation(...)</code> or
   * <code>Style(...)</code> from an edge specification.
   *
   * @param expr an edge specification, possibly wrapped
   * @return the unwrapped edge or <code>expr</code> itself, if it isn't wrapped
   */
  public static IExpr unwrapEdge(IExpr expr) {
    return org.matheclipse.core.expression.EdgeUtil.unwrapEdge(expr);
  }

  /**
   * The plain vertices of <code>Graph({v1, v2, ...}, edges)</code>. A vertex written as
   * <code>Annotation(v, {VertexSize -> s, VertexStyle -> c})</code> or <code>Style(v, c)</code> is
   * the vertex <code>v</code>, and what it carries becomes a per-vertex rule in
   * <code>options</code>, as in <code>VertexSize -> {v -> s}</code>. Without this the annotated
   * vertex and the plain <code>v</code> of the edges were two different vertices.
   *
   * @param vertices the vertex list as written
   * @param options the graph options, which receive the per-vertex rules
   * @return the vertex list without the wrappers
   */
  public static IAST stripVertexAnnotations(IAST vertices, IASTAppendable options) {
    IASTAppendable result = F.ListAlloc(vertices.argSize());
    for (int i = 1; i < vertices.size(); i++) {
      IExpr v = vertices.get(i);
      if (v.isAST(S.Annotation, 3)) {
        IExpr vertex = v.first();
        IExpr properties = v.second();
        IAST list = properties.isList() ? (IAST) properties : F.list(properties);
        for (IExpr property : list) {
          if (property.isRuleAST()) {
            addProperty(options, property.first(), vertex, property.second());
          }
        }
        result.append(vertex);
      } else if (v.isAST(S.Style) && v.argSize() >= 2) {
        addProperty(options, S.VertexStyle, v.first(), styleDirective((IAST) v));
        result.append(v.first());
      } else {
        result.append(v);
      }
    }
    return result;
  }

  /**
   * The styles of <code>Style(x, s1, s2, ...)</code> as one directive.
   *
   * @param style a <code>Style(x, ...)</code> expression with at least one style
   */
  public static IExpr styleDirective(IAST style) {
    if (style.argSize() == 2) {
      return style.second();
    }
    IASTAppendable directive = F.ast(S.Directive, style.argSize() - 1);
    for (int i = 2; i < style.size(); i++) {
      directive.append(style.get(i));
    }
    return directive;
  }

  /**
   * Add <code>item -> value</code> to the per-item rules of the option <code>key</code>, as in
   * <code>VertexStyle -> {v1 -> Red, v2 -> Blue}</code>. A value the option had for every item
   * stays in the list, as its one element that is not a rule.
   *
   * @param options the graph options
   * @param key the option name, for example <code>VertexStyle</code>
   * @param item a vertex or an edge
   * @param value the value for <code>item</code>
   */
  public static void addProperty(IASTAppendable options, IExpr key, IExpr item, IExpr value) {
    IExpr rule = F.Rule(item, value);
    for (int i = 1; i < options.size(); i++) {
      IExpr option = options.get(i);
      if (option.isRuleAST() && option.first().equals(key)) {
        IExpr old = option.second();
        IASTAppendable list;
        if (isPropertyRuleList(old)) {
          list = ((IAST) old).copyAppendable();
        } else {
          list = F.ListAlloc(2);
          list.append(old);
        }
        list.append(rule);
        options.set(i, F.Rule(key, list));
        return;
      }
    }
    options.append(F.Rule(key, F.list(rule)));
  }

  /**
   * Whether an option value gives one value per vertex or edge, as in
   * <code>{v1 -> Red, v2 -> Blue}</code>.
   */
  public static boolean isPropertyRuleList(IExpr value) {
    return value.isList() && ((IAST) value).exists(x -> x.isRuleAST());
  }

  /**
   * The value a per-vertex option list gives <code>vertex</code>; the last rule for it wins.
   *
   * @return the value or {@link F#NIL} if the list has no rule for <code>vertex</code>
   */
  public static IExpr vertexProperty(IExpr value, IExpr vertex) {
    if (isPropertyRuleList(value)) {
      IAST list = (IAST) value;
      for (int i = list.argSize(); i >= 1; i--) {
        IExpr item = list.get(i);
        if (item.isRuleAST() && item.first().equals(vertex)) {
          return item.second();
        }
      }
    }
    return F.NIL;
  }

  /**
   * The value a per-edge option list gives the edge from <code>source</code> to
   * <code>target</code>; an undirected edge matches either way round.
   *
   * @return the value or {@link F#NIL} if the list has no rule for the edge
   */
  public static IExpr edgeProperty(IExpr value, IExpr source, IExpr target, boolean directed) {
    if (isPropertyRuleList(value)) {
      IAST list = (IAST) value;
      for (int i = list.argSize(); i >= 1; i--) {
        IExpr item = list.get(i);
        if (item.isRuleAST()) {
          IExpr edge = unwrapEdge(item.first());
          if (edge.isAST() && edge.argSize() == 2) {
            IExpr a = edge.first();
            IExpr b = edge.second();
            if ((a.equals(source) && b.equals(target))
                || (!directed && a.equals(target) && b.equals(source))) {
              return item.second();
            }
          }
        }
      }
    }
    return F.NIL;
  }

  /**
   * The weights of <code>edges</code> in their order, from a list of rules like
   * <code>{b <-> c -> 3, a <-> b -> 1}</code>; an edge without a rule takes the value of the list
   * that is not a rule.
   *
   * @return the list of weights or {@link F#NIL} if an edge has no weight
   */
  public static IAST edgeWeightsInOrder(IAST edges, IExpr weights) {
    IASTAppendable result = F.ListAlloc(edges.argSize());
    IExpr fallback = propertyDefault(weights);
    for (IExpr item : edges) {
      IExpr edge = unwrapEdge(item);
      if (!edge.isAST() || edge.argSize() != 2) {
        return F.NIL;
      }
      boolean directed = edge.isAST(S.DirectedEdge, 3) || edge.isRuleAST();
      IExpr weight = edgeProperty(weights, edge.first(), edge.second(), directed).orElse(fallback);
      if (weight.isNIL()) {
        return F.NIL;
      }
      result.append(weight);
    }
    return result;
  }

  /**
   * The value of a per-item option list that is not a rule: the value for every item without one.
   *
   * @return the value or {@link F#NIL} if the list has none
   */
  public static IExpr propertyDefault(IExpr value) {
    if (value.isList()) {
      IAST list = (IAST) value;
      for (int i = list.argSize(); i >= 1; i--) {
        if (!list.get(i).isRuleAST()) {
          return list.get(i);
        }
      }
    }
    return F.NIL;
  }

  /** Whether <code>edge</code> is <code>DirectedEdge(u, v, tag)</code> or <code>UndirectedEdge(u, v, tag)</code>. */
  public static boolean isTaggedEdge(IExpr edge) {
    return edge.argSize() == 3 && (edge.isAST(S.DirectedEdge) || edge.isAST(S.UndirectedEdge));
  }

  /**
   * Whether two entries of the edge list <code>edges</code> join the same end points, without a
   * tag; an undirected edge joins them either way round.
   */
  public static boolean hasParallelEdges(IAST edges) {
    java.util.Set<IExpr> seen = new java.util.HashSet<IExpr>();
    for (int i = 1; i < edges.size(); i++) {
      IExpr edge = unwrapEdge(edges.get(i));
      if (!edge.isAST() || edge.argSize() != 2) {
        continue;
      }
      boolean directed = edge.isRuleAST() || edge.isAST(S.DirectedEdge);
      IExpr u = edge.first();
      IExpr v = edge.second();
      IExpr key = directed || u.compareTo(v) <= 0 ? F.list(F.booleSymbol(directed), u, v)
          : F.list(F.booleSymbol(directed), v, u);
      if (!seen.add(key)) {
        return true;
      }
    }
    return false;
  }

  /** Whether two edges of <code>graph</code> join the same end points. */
  public static boolean hasParallelEdges(Graph<IExpr, ?> graph) {
    return graph.getType().isAllowingMultipleEdges() && hasEdgeCopies(graph);
  }

  private static <E> boolean hasEdgeCopies(Graph<IExpr, E> graph) {
    for (E edge : graph.edgeSet()) {
      if (graph.getAllEdges(graph.getEdgeSource(edge), graph.getEdgeTarget(edge)).size() > 1) {
        return true;
      }
    }
    return false;
  }

  /** Whether an edge of <code>graph</code> carries a tag. */
  public static boolean hasTaggedEdges(Graph<IExpr, ?> graph) {
    for (Object edge : graph.edgeSet()) {
      if (edgeTag(edge) != null) {
        return true;
      }
    }
    return false;
  }

  /**
   * Test if the graph mixes <code>DirectedEdge</code> and <code>UndirectedEdge</code> entries. Such
   * a graph is stored as a directed pseudograph whose undirected edges carry the
   * {@link ExprEdge#isUndirected()} flag, so the JGraphT {@link GraphType} reports it as directed.
   *
   * @param graph
   */
  public static boolean isMixedGraph(Graph<IExpr, ?> graph) {
    if (!graph.getType().isDirected()) {
      return false;
    }
    for (Object edge : graph.edgeSet()) {
      if (edge instanceof ExprEdge && ((ExprEdge) edge).isUndirected()) {
        return true;
      }
    }
    return false;
  }

  /**
   * Create a JGraphT graph for the given {@link EdgeListType}, which may be directed, undirected
   * or mixed. A mixed graph has no counterpart in the JGraphT library and is represented by a directed
   * pseudograph whose undirected edges carry the {@link ExprEdge#isUndirected()} flag.
   *
   * @param t the graph type determined by {@link IAST#isListOfEdges()}
   * @param vertices an explicit list of vertices or {@link F#NIL}
   * @param edges the list of edge specifications
   */
  private static Graph<IExpr, ExprEdge> buildGraph(EdgeListType t, final IAST vertices,
      final IAST edges) {
    final boolean mixed = t == EdgeListType.MIXED;
    // the edges of an edge-tagged graph may run in parallel, told apart by their tags; parallel
    // edges without tags stay too, told apart by their position
    final boolean multi =
        edges.exists(e -> isTaggedEdge(unwrapEdge(e))) || hasParallelEdges(edges);
    Graph<IExpr, ExprEdge> resultGraph;
    if (mixed || (multi && t == EdgeListType.DIRECTED)) {
      resultGraph = new DirectedPseudograph<IExpr, ExprEdge>(ExprEdge.class);
    } else if (multi) {
      resultGraph = new Pseudograph<IExpr, ExprEdge>(ExprEdge.class);
    } else if (t == EdgeListType.DIRECTED) {
      resultGraph = new DefaultDirectedGraph<IExpr, ExprEdge>(ExprEdge.class);
    } else {
      resultGraph = new DefaultUndirectedGraph<IExpr, ExprEdge>(ExprEdge.class);
    }
    if (vertices.isList()) {
      for (int i = 1; i < vertices.size(); i++) {
        resultGraph.addVertex(vertices.get(i));
      }
    }

    for (int i = 1; i < edges.size(); i++) {
      IAST edge = (IAST) unwrapEdge(edges.get(i));
      resultGraph.addVertex(edge.arg1());
      resultGraph.addVertex(edge.arg2());
      if (mixed || multi) {
        IExpr head = edge.head();
        boolean undirected = mixed && (head == S.UndirectedEdge || head == S.TwoWayRule);
        resultGraph.addEdge(edge.arg1(), edge.arg2(),
            new ExprEdge(undirected, i, isTaggedEdge(edge) ? edge.arg3() : null));
      } else {
        resultGraph.addEdge(edge.arg1(), edge.arg2());
      }
    }
    return resultGraph;
  }

  public static GraphExpr<ExprEdge> newInstance(final IAST vertices, final IAST edges) {
    EdgeListType t = edges.isListOfEdges();
    if (t != null) {
      return newInstance(buildGraph(t, vertices, edges));
    }

    return null;
  }

  /**
   * Create a <code>Graph<IExpr, ExprWeightedEdge></code> or <code>Graph<IExpr, ExprEdge></code>. In
   * the case of a list of edges the method returns also a graph.
   *
   * @param arg1
   */
  public static GraphExpr<?> newInstance(IExpr arg1) {
    if (arg1.isList()) {
      EdgeListType t = arg1.isListOfEdges();
      if (t != null) {
        return newInstance(buildGraph(t, F.NIL, (IAST) arg1));
      }
      return null;
    }
    if (arg1.head() == S.Graph && arg1 instanceof GraphExpr) {
      return (GraphExpr<?>) arg1;
    }
    if (arg1.isASTSizeGE(S.Graph, 2)) {
      arg1 = arg1.first();

      EdgeListType t = arg1.isListOfEdges();
      if (t != null) {
        return newInstance(buildGraph(t, F.NIL, (IAST) arg1));
      }
    }

    return null;
  }

  public static IASTAppendable vertexToIExpr(Graph<IExpr, ?> graph) {
    return F.mapSet(graph.vertexSet(), x -> x);
  }

  /**
   * Return an array of 2 lists. At index 0 the list of edges. At index 1 the list of corresponding
   * weights.
   *
   * @param graph
   * @return an array of 2 lists. At index 0 the list of edges. At index 1 the list of corresponding
   *         weights.
   */
  // public static IASTAppendable[] weightedEdgesToIExpr(Graph<IExpr, ExprWeightedEdge> graph) {
  //
  // Set<ExprWeightedEdge> edgeSet = graph.edgeSet();
  // IASTAppendable edges = F.ListAlloc(edgeSet.size());
  // IASTAppendable weights = F.ListAlloc(edgeSet.size());
  // GraphType type = graph.getType();
  // if (type.isDirected()) {
  // for (ExprWeightedEdge edge : edgeSet) {
  // edges.append(F.DirectedEdge(edge.lhs(), edge.rhs()));
  // weights.append(edge.weight());
  // }
  // } else {
  // for (ExprWeightedEdge edge : edgeSet) {
  // edges.append(F.UndirectedEdge(edge.lhs(), edge.rhs()));
  // weights.append(edge.weight());
  // }
  // }
  // return new IASTAppendable[] {edges, weights};
  // }

  /** The adjacency matrix of a weighted graph; parallel edges add up. */
  public static IExpr weightedGraphToAdjacencyMatrix(Graph<IExpr, ExprWeightedEdge> g) {
    return graphToAdjacencyMatrix(g);
  }

  public static IExpr weightedGraphToWeightedAdjacencyMatrix(Graph<IExpr, ExprWeightedEdge> g) {
    Set<IExpr> vertexSet = g.vertexSet();
    int size = vertexSet.size();
    IdentityHashMap<IExpr, Integer> map = new IdentityHashMap<IExpr, Integer>();
    int indx = 1;
    for (IExpr expr : vertexSet) {
      map.put(expr, indx++);
    }

    final Trie<int[], IExpr> trie = Config.TRIE_INT2EXPR_BUILDER.build();
    boolean directed = g.getType().isDirected();
    // the weights of parallel edges add up; a directed edge gives only its own entry
    java.util.Map<Long, IExpr> sums = new java.util.LinkedHashMap<Long, IExpr>();
    for (ExprWeightedEdge edge : g.edgeSet()) {
      int from = map.get(edge.lhs());
      int to = map.get(edge.rhs());
      IExpr weight = edge.weightExpr();
      sums.merge(((long) from << 32) | to, weight, (a, b) -> S.Plus.of(a, b));
      if (!directed && from != to) {
        sums.merge(((long) to << 32) | from, weight, (a, b) -> S.Plus.of(a, b));
      }
    }
    for (java.util.Map.Entry<Long, IExpr> entry : sums.entrySet()) {
      long key = entry.getKey();
      trie.put(new int[] {(int) (key >>> 32), (int) key}, entry.getValue());
    }
    return new SparseArrayExpr(trie, new int[] {size, size}, F.C0, false);
  }

  IAST options = F.CEmptyList;
  boolean sparseArrayFormat = false;

  /**
   * No-argument constructor required for {@link Externalizable} deserialization. Initializes the
   * expression with the {@link S#Graph} head and a null data payload.
   */
  public GraphExpr() {
    super(S.Graph, null);
  }

  protected GraphExpr(final Graph<IExpr, T> graph) {
    this(graph, false);
  }

  protected GraphExpr(final Graph<IExpr, T> graph, boolean sparseArrayFormat) {
    super(S.Graph, graph);
    this.sparseArrayFormat = sparseArrayFormat;
  }

  protected GraphExpr(final Graph<IExpr, T> graph, IAST options) {
    super(S.Graph, graph);
    this.options = unwrapAnnotations(options);
  }

  /**
   * Replace a one-element list <code>{value}</code> of a vertex or edge annotation, the form
   * {@link #options(boolean)} lists it in, by its value for all vertices or edges.
   *
   * @param options the graph options
   * @return <code>options</code> itself if no annotation is wrapped, otherwise a changed copy
   */
  private static IAST unwrapAnnotations(IAST options) {
    IASTAppendable result = F.NIL;
    for (int i = 1; i < options.size(); i++) {
      IExpr option = options.get(i);
      if (option.isRuleAST() && WRAPPED_ANNOTATIONS.contains(option.first())
          && option.second().isList1() && !option.second().first().isRuleAST()) {
        if (result.isNIL()) {
          result = options.copyAppendable();
        }
        result.set(i, ((IAST) option).setAtCopy(2, option.second().first()));
      }
    }
    return result.isNIL() ? options : result;
  }

  @Override
  public IExpr copy() {
    return new GraphExpr<T>(fData, options.copyAppendable());
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof GraphExpr) {
      return isSameGraph((GraphExpr<?>) obj);
    }
    return false;
  }

  /**
   * Two graphs are the same only with the same vertices and edges in the same order, the same edge
   * weights and the same options. A graph with its edges listed in another order is a different
   * graph, for <code>SameQ</code> as for <code>Equal</code>.
   */
  private boolean isSameGraph(GraphExpr<?> other) {
    return fData.equals(other.fData)
        && fullForm((AbstractBaseGraph<IExpr, ?>) fData, false)
            .equals(fullForm((AbstractBaseGraph<IExpr, ?>) other.fData, false))
        && options.equals(other.options);
  }

  /** Two graphs are equal only if they are the same graph, see {@link #equals(Object)}. */
  @Override
  public IExpr.COMPARE_TERNARY equalTernary(IExpr that, EvalEngine engine) {
    if (that instanceof GraphExpr) {
      return equals(that) ? IExpr.COMPARE_TERNARY.TRUE : IExpr.COMPARE_TERNARY.FALSE;
    }
    return super.equalTernary(that, engine);
  }

  /**
   * Convert a graph into an {@link IAST} full form expression.
   * 
   */
  @Override
  public IAST fullForm() {
    return fullForm((AbstractBaseGraph<IExpr, ExprEdge>) toData(), sparseArrayFormat);
  }

  /**
   * Return the list of options associated with this graph expression.
   *
   * @return the options of the graph expression or {@link F#CEmptyList} if no options are set.
   */
  public IAST options() {
    return options;
  }

  /**
   * The options given to this graph, sorted by their names and followed by the edge and vertex
   * weights. A vertex or edge annotation given one value for all vertices or edges is listed as a
   * one-element list of that value.
   */
  @Override
  public IAST options(boolean all) {
    IASTAppendable result = F.ListAlloc(options.argSize());
    IASTAppendable weights = F.ListAlloc();
    for (int i = 1; i < options.size(); i++) {
      IExpr option = options.get(i);
      if (option.isRuleAST()) {
        if (option.first() == S.EdgeWeight || option.first() == S.VertexWeight) {
          weights.append(option);
          continue;
        }
        if (!option.second().isList() && WRAPPED_ANNOTATIONS.contains(option.first())) {
          option = ((IAST) option).setAtCopy(2, F.list(option.second()));
        }
        result.append(option);
      }
    }
    EvalAttributes.sort(result);
    EvalAttributes.sort(weights);
    result.appendArgs(weights);
    return result;
  }


  @Override
  public int hashCode() {
    return (fData == null) ? 283 : 283 + fData.hashCode();
  }

  @Override
  public int hierarchy() {
    return GRAPHEXPRID;
  }

  public boolean isUndirectedGraph() {
    return fData instanceof SimpleGraph;
  }

  /**
   * Test if the graph has edge weights; a weighted multigraph or edge-tagged graph is a weighted
   * pseudograph.
   *
   * @return <code>true</code> if the graph is a weighted graph
   */
  public boolean isWeightedGraph() {
    return fData != null && fData.getType().isWeighted();
  }

  @Override
  public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
    IAST ast = (IAST) in.readObject();
    if (!ast.isAST(S.Graph, 3, 4)) {
      throw new IOException("Not a valid Graph expression.");
    }
    this.fData = createGraph(ast);

  }

  public void setOptions(IAST options) {
    this.options = unwrapAnnotations(options);
  }

  @Override
  public String toHTML() {
    // the picture Graph draws everywhere else, as SVG in a plain page
    IAST graphics = new GraphGraphics(this).toGraphics();
    StringBuilder svg = new StringBuilder();
    if (!graphics.isPresent()
        || !GraphicsUtil.renderGraphics2DSVG(svg, graphics, EvalEngine.get())) {
      return null;
    }
    return Strings.CS.replace(Config.HTML_PAGE, "`1`", svg.toString());
  }

  @Override
  public String toString() {
    if (fData instanceof AbstractBaseGraph) {
      AbstractBaseGraph<IExpr, ?> g = (AbstractBaseGraph<IExpr, ?>) fData;
      if (g.getType().isWeighted()) {
        return fullForm(g, false).toString();
      }
      return fullForm(g, false).toString();
    }

    return fHead + "[" + fData.toString() + "]";
  }

  @Override
  public void writeExternal(ObjectOutput out) throws IOException {
    IAST fullForm = fullForm();
    out.writeObject(fullForm);
  }

  /** {@inheritDoc} */
  @Override
  public void graphExport(java.io.Writer writer, org.matheclipse.core.io.Extension format)
      throws java.io.IOException {
    @SuppressWarnings("unchecked")
    Graph<IExpr, org.jgrapht.graph.DefaultEdge> graph =
        (Graph<IExpr, org.jgrapht.graph.DefaultEdge>) toData();
    try {
      switch (format) {
        case DOT:
          org.jgrapht.nio.dot.DOTExporter<IExpr, org.jgrapht.graph.DefaultEdge> dotExporter =
              new org.jgrapht.nio.dot.DOTExporter<>();
          dotExporter.setGraphAttributeProvider(() -> {
            java.util.Map<String, org.jgrapht.nio.Attribute> map =
                new java.util.LinkedHashMap<String, org.jgrapht.nio.Attribute>();
            map.put("overlap", org.jgrapht.nio.DefaultAttribute.createAttribute("false"));
            map.put("splines", org.jgrapht.nio.DefaultAttribute.createAttribute("true"));
            return map;
          });
          dotExporter.exportGraph(graph, writer);
          return;
        case GRAPHML:
          new org.jgrapht.nio.graphml.GraphMLExporter<IExpr, org.jgrapht.graph.DefaultEdge>()
              .exportGraph(graph, writer);
          return;
        default:
          // DEFAULT: an edge-list CSV
          new org.jgrapht.nio.csv.CSVExporter<IExpr, org.jgrapht.graph.DefaultEdge>(
              v -> String.valueOf(v), org.jgrapht.nio.csv.CSVFormat.EDGE_LIST, ';')
                  .exportGraph(graph, writer);
      }
    } catch (org.jgrapht.nio.ExportException e) {
      throw new java.io.IOException(e);
    }
  }

}
