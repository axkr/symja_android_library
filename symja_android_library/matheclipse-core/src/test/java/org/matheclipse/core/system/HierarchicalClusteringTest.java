package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Clusters of strings, <code>ClusterClassify</code> and the linkages of <code>Dendrogram</code>. */
public class HierarchicalClusteringTest extends ExprEvaluatorTestCase {

  @Test
  public void testFindClustersOfStrings() {
    check("FindClusters({\"kitten\",\"mitten\",\"sun\",\"run\"})", //
        "{{kitten,mitten},{sun,run}}");
    check("FindClusters({\"kitten\",\"mitten\",\"sun\",\"run\"},4)", //
        "{{kitten},{mitten},{sun},{run}}");
    check("FindClusters({\"x\",\"x\"})", //
        "{{x,x}}");
  }

  @Test
  public void testDensityBasedClusters() {
    // the point far from the others belongs to no cluster
    check("FindClusters({{1,1},{1,2},{2,1},{50,50},{20,20},{20,21},{21,20}},2.0,2,"
        + "Method->\"DBSCAN\")", //
        "{{{1,1},{1,2},{2,1}},{{20,20},{20,21},{21,20}}}");
    check("FindClusters({1,2,3,30,31,32},1.5,2,Method->\"DBSCAN\","
        + "DistanceFunction->EuclideanDistance)", //
        "{{1,2,3},{30,31,32}}");
    // only this method has two parameters
    check("FindClusters({1,2,3,30,31,32},2,2)", //
        "FindClusters({1,2,3,30,31,32},2,2)");
  }

  @Test
  public void testClusterClassify() {
    check("c=ClusterClassify({2.,2.5,31.,32.,77.,78.5});c[{0,40,90}]", //
        "{1,2,3}");
    check("c[31.5,\"Probabilities\"]", //
        "<|1->0.0,2->1.0,3->0.0|>");
    check("ClusterClassify({2.,2.5,31.,32.,77.,78.5},2)[{2,78}]", //
        "{1,2}");
    check("ClusterClassify({3.,3.,3.})[8]", //
        "1");
    check("ClusterClassify({{1,1},{1,2},{8,9},{9,9}})[{{0,0},{7,7}}]", //
        "{1,2}");
    check("ClusterClassify({\"kitten\",\"mitten\",\"sun\",\"run\"})[{\"bitten\",\"fun\"}]", //
        "{1,2}");
  }

  @Test
  public void testClusterClassifyInvalid() {
    check("ClusterClassify({1,2,3},0)", //
        "ClusterClassify({1,2,3},0)");
    check("ClusterClassify(q)", //
        "ClusterClassify(q)");
  }

  @Test
  public void testDendrogramOfStrings() {
    check("Cases(Dendrogram({\"pin\",\"pan\",\"wolf\"}),Text(s_,__):>s,Infinity)", //
        "{pin,pan,wolf}");
  }

  /** The input form gives the same classifier again. */
  @Test
  public void testClusterClassifyInputForm() {
    check("c=ClusterClassify({\"kitten\",\"mitten\",\"sun\",\"run\"});"
        + "d=ToExpression(ToString(c,InputForm));{c===d,d[{\"bitten\",\"fun\"}]}", //
        "{True,{1,2}}");
    // with one class
    check("c=ClusterClassify({3.,3.,3.});d=ToExpression(ToString(c,InputForm));{c===d,d[8]}", //
        "{True,1}");
    check("Information(ClusterClassify({\"ab\",\"ac\",\"wxyz\"}),\"MethodOption\")", //
        "Method->{NearestNeighbors,DistanceFunction->EditDistance}");
  }

  /** The table of the distances doesn't fit into the memory. */
  @Test
  public void testTooManyElements() {
    // the evaluation is stopped
    check("FindClusters(Table(ToString(k),{k,5000}))", //
        "FindClusters(Table(ToString(k),{k,5000}))");
    check("ClusteringTree(Range(5000))", //
        "ClusteringTree(Range(5000))");
  }
}
