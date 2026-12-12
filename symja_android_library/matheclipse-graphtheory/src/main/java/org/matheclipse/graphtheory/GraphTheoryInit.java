package org.matheclipse.graphtheory;

import org.matheclipse.core.expression.S;
import org.matheclipse.graphtheory.builtin.GraphDataFunctions;
import org.matheclipse.graphtheory.builtin.GraphFunctions;

/**
 * Registers the graph theory functions of the <code>matheclipse-graphtheory</code> module with the
 * evaluation engine. Call this after <code>F.initSymja()</code>;
 * <code>org.matheclipse.io.IOInit</code> already does so for the servlets and the consoles, and
 * <code>org.matheclipse.api.Pods</code> for the API server.
 *
 * <p>
 * <code>matheclipse-core</code> owns the <code>Graph</code>, <code>VertexList</code>, ... symbols
 * but no longer implements them: without this module they stay unevaluated, exactly as
 * <code>SunPosition</code> does without <code>matheclipse-astro</code>.
 */
public class GraphTheoryInit {

  public static void init() {
    GraphFunctions.initialize();
    GraphDataFunctions.initialize();

    S.AcyclicGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.AcyclicGraphQ());
    S.CirculantGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.CirculantGraph());
    S.DegreeCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.DegreeCentrality());
    S.EccentricityCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.EccentricityCentrality());
    S.EdgeIndex.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeIndex());
    S.EdgeWeightedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeWeightedGraphQ());
    S.HITSCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.HITSCentrality());
    S.HararyGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.HararyGraph());
    S.TuranGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.TuranGraph());
    S.KnightTourGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.KnightTourGraph());
    S.WeightedAdjacencyGraph
        .setEvaluator(new org.matheclipse.graphtheory.reflection.WeightedAdjacencyGraph());
    S.VertexIndex.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexIndex());
    S.VertexReplace.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexReplace());
    S.SimpleGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.SimpleGraphQ());
    S.LoopFreeGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.LoopFreeGraphQ());
    S.EmptyGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.EmptyGraphQ());
    S.UndirectedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.UndirectedGraphQ());
    S.MixedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.MixedGraphQ());
    S.DirectedGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.DirectedGraph());
    S.UndirectedGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.UndirectedGraph());
    S.ReverseGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.ReverseGraph());
    S.GraphDensity.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphDensity());
    S.GraphTriangleCount.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphTriangleCount());
    S.GraphDistanceMatrix.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphDistanceMatrix());
    S.MeanGraphDistance.setEvaluator(new org.matheclipse.graphtheory.reflection.MeanGraphDistance());
    S.PageRankCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.PageRankCentrality());
    S.KatzCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.KatzCentrality());
    S.EdgeBetweennessCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeBetweennessCentrality());
    S.EdgeConnectivity.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeConnectivity());
    S.FindEdgeCut.setEvaluator(new org.matheclipse.graphtheory.reflection.FindEdgeCut());
    S.FindMinimumCut.setEvaluator(new org.matheclipse.graphtheory.reflection.FindMinimumCut());
    S.FindVertexCut.setEvaluator(new org.matheclipse.graphtheory.reflection.FindVertexCut());
    S.FindPath.setEvaluator(new org.matheclipse.graphtheory.reflection.FindPath());
    S.FindHamiltonianPath.setEvaluator(new org.matheclipse.graphtheory.reflection.FindHamiltonianPath());
    S.AdjacencyGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.AdjacencyGraph());
    S.AdjacencyList.setEvaluator(new org.matheclipse.graphtheory.reflection.AdjacencyList());
    S.GraphHub.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphHub());
    S.IncidenceList.setEvaluator(new org.matheclipse.graphtheory.reflection.IncidenceList());
    S.VertexComponent
        .setEvaluator(new org.matheclipse.graphtheory.reflection.VertexComponent(false));
    S.VertexInComponent
        .setEvaluator(new org.matheclipse.graphtheory.reflection.VertexComponent(false));
    S.VertexOutComponent
        .setEvaluator(new org.matheclipse.graphtheory.reflection.VertexComponent(true));
    S.FindEdgeColoring.setEvaluator(new org.matheclipse.graphtheory.reflection.FindEdgeColoring());
    S.IndependentVertexSetQ
        .setEvaluator(new org.matheclipse.graphtheory.reflection.IndependentVertexSetQ());
    S.IndependentEdgeSetQ
        .setEvaluator(new org.matheclipse.graphtheory.reflection.IndependentEdgeSetQ());
    S.FindClique.setEvaluator(new org.matheclipse.graphtheory.reflection.FindClique());
    S.FindKClique.setEvaluator(new org.matheclipse.graphtheory.reflection.FindKClique());
    S.FindGraphCommunities
        .setEvaluator(new org.matheclipse.graphtheory.reflection.FindGraphCommunities());
    S.FindKClan.setEvaluator(new org.matheclipse.graphtheory.reflection.FindKClan());
    S.FindKClub.setEvaluator(new org.matheclipse.graphtheory.reflection.FindKClub());
    S.LuccioSamiComponents
        .setEvaluator(new org.matheclipse.graphtheory.reflection.LuccioSamiComponents());
    S.LambdaComponents.setEvaluator(new org.matheclipse.graphtheory.reflection.LambdaComponents());
    S.KCoreComponents.setEvaluator(new org.matheclipse.graphtheory.reflection.KCoreComponents());
    S.FindKPlex.setEvaluator(new org.matheclipse.graphtheory.reflection.FindKPlex());
    S.FindIndependentVertexSet
        .setEvaluator(new org.matheclipse.graphtheory.reflection.FindIndependentVertexSet());
    S.EdgeCoverQ.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeCoverQ());
    S.VertexCoverQ.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexCoverQ());
    S.FindEdgeCover.setEvaluator(new org.matheclipse.graphtheory.reflection.FindEdgeCover());
    S.FindPostmanTour.setEvaluator(new org.matheclipse.graphtheory.reflection.FindPostmanTour());
    S.FindIndependentEdgeSet
        .setEvaluator(new org.matheclipse.graphtheory.reflection.FindIndependentEdgeSet());
    S.FindPlanarColoring
        .setEvaluator(new org.matheclipse.graphtheory.reflection.FindPlanarColoring());
    S.PlanarFaceList.setEvaluator(new org.matheclipse.graphtheory.reflection.PlanarFaceList());
    S.DualPlanarGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.DualPlanarGraph());
    S.EdgeChromaticNumber
        .setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeChromaticNumber());
    S.ChromaticPolynomial
        .setEvaluator(new org.matheclipse.graphtheory.reflection.ChromaticPolynomial());
    S.CompleteGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.CompleteGraphQ());
    S.CompleteKaryTree.setEvaluator(new org.matheclipse.graphtheory.reflection.CompleteKaryTree());
    S.ConnectedGraphComponents
        .setEvaluator(new org.matheclipse.graphtheory.reflection.ConnectedGraphComponents());
    S.DirectedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.DirectedGraphQ());
    S.EdgeAdd.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeAdd());
    S.EdgeContract.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeContract());
    S.EdgeDelete.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeDelete());
    S.FindVertexColoring
        .setEvaluator(new org.matheclipse.graphtheory.reflection.FindVertexColoring());
    S.GlobalClusteringCoefficient
        .setEvaluator(new org.matheclipse.graphtheory.reflection.GlobalClusteringCoefficient());
    S.Graph3D.setEvaluator(new org.matheclipse.graphtheory.graphics.Graph3D());
    S.GraphPlot3D.setEvaluator(new org.matheclipse.graphtheory.graphics.GraphPlot3D());
    S.GraphDistance.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphDistance());
    S.IncidenceMatrix.setEvaluator(new org.matheclipse.graphtheory.reflection.IncidenceMatrix());
    S.KaryTree.setEvaluator(new org.matheclipse.graphtheory.reflection.KaryTree());
    S.KirchhoffMatrix.setEvaluator(new org.matheclipse.graphtheory.reflection.KirchhoffMatrix());
    S.LocalClusteringCoefficient
        .setEvaluator(new org.matheclipse.graphtheory.reflection.LocalClusteringCoefficient());
    S.MeanClusteringCoefficient
        .setEvaluator(new org.matheclipse.graphtheory.reflection.MeanClusteringCoefficient());
    S.NeighborhoodGraph
        .setEvaluator(new org.matheclipse.graphtheory.reflection.NeighborhoodGraph());
    S.Subgraph.setEvaluator(new org.matheclipse.graphtheory.reflection.Subgraph());
    S.VertexConnectivity
        .setEvaluator(new org.matheclipse.graphtheory.reflection.VertexConnectivity());
    S.WeaklyConnectedComponents
        .setEvaluator(new org.matheclipse.graphtheory.reflection.WeaklyConnectedComponents());
    S.TopologicalSort.setEvaluator(new org.matheclipse.graphtheory.reflection.TopologicalSort());
    S.TreeGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.TreeGraph());
    S.TreeGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.TreeGraphQ());
    S.TreePlot.setEvaluator(new org.matheclipse.graphtheory.reflection.TreePlot());
    S.LayeredGraphPlot
        .setEvaluator(new org.matheclipse.graphtheory.reflection.LayeredGraphPlot());
    S.CommunityGraphPlot
        .setEvaluator(new org.matheclipse.graphtheory.reflection.CommunityGraphPlot());
    S.VertexAdd.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexAdd());
    S.VertexChromaticNumber
        .setEvaluator(new org.matheclipse.graphtheory.reflection.VertexChromaticNumber());
    S.VertexContract.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexContract());
    S.VertexDegree.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexDegree());
    S.VertexDelete.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexDelete());
    S.VertexInDegree.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexInDegree());
    S.VertexOutDegree.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexOutDegree());
    S.MultigraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.MultigraphQ());
    S.EdgeTaggedGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeTaggedGraph());
    S.EdgeTaggedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeTaggedGraphQ());
    S.EdgeTags.setEvaluator(new org.matheclipse.graphtheory.reflection.EdgeTags());
    S.PlanarGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.PlanarGraph());
    S.VertexWeightedGraphQ.setEvaluator(new org.matheclipse.graphtheory.reflection.VertexWeightedGraphQ());
    S.SimpleGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.SimpleGraph());
    S.DeBruijnGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.DeBruijnGraph());
    S.RelationGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.RelationGraph());
    S.NearestNeighborGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.NearestNeighborGraph());
    S.IncidenceGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.IncidenceGraph());
    S.KirchhoffGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.KirchhoffGraph());
    S.TransitiveClosureGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.TransitiveClosureGraph());
    S.TransitiveReductionGraph.setEvaluator(new org.matheclipse.graphtheory.reflection.TransitiveReductionGraph());
    S.GraphAssortativity.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphAssortativity());
    S.GraphReciprocity.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphReciprocity());
    S.GraphLinkEfficiency.setEvaluator(new org.matheclipse.graphtheory.reflection.GraphLinkEfficiency());
    S.MeanNeighborDegree.setEvaluator(new org.matheclipse.graphtheory.reflection.MeanNeighborDegree());
    S.MeanDegreeConnectivity.setEvaluator(new org.matheclipse.graphtheory.reflection.MeanDegreeConnectivity());
    S.RadialityCentrality.setEvaluator(new org.matheclipse.graphtheory.reflection.RadialityCentrality());
    S.FindFundamentalCycles.setEvaluator(new org.matheclipse.graphtheory.reflection.FindFundamentalCycles());
    S.TuttePolynomial.setEvaluator(new org.matheclipse.graphtheory.reflection.TuttePolynomial());
    S.AnnotationKeys.setEvaluator(new org.matheclipse.graphtheory.reflection.AnnotationKeys());
    S.AnnotationDelete.setEvaluator(new org.matheclipse.graphtheory.reflection.AnnotationDelete());
    S.PropertyList.setEvaluator(new org.matheclipse.graphtheory.reflection.AnnotationKeys());
  }

  private GraphTheoryInit() {}
}
