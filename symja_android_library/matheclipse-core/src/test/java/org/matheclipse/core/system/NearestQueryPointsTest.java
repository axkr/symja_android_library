package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Nearest with a list of query points, which gives one result for each point, and the "Element",
 * "Index" and "Distance" properties of <code>data -&gt; prop</code>; CellularAutomaton rule
 * associations.
 */
public class NearestQueryPointsTest extends ExprEvaluatorTestCase {

  @Test
  public void testQueryPointsThreadByShape() {
    // numbers: a list of query numbers is a list of points, not one vector
    check("Nearest({2, 7, 11}, {3, 10})", //
        "{{2},{11}}");
    check("Nearest({2, 7, 11}, {9})", //
        "{{7,11}}");
    // vectors: a matrix of query vectors
    check("Nearest({{1, 1}, {4, 0}, {6, 5}}, {{0, 0}, {6, 4}})", //
        "{{{1,1}},{{6,5}}}");
    // a single point keeps the single result
    check("Nearest({3, 8, 20}, 10)", //
        "{8}");
    check("Nearest({{1, 2}, {5, 5}}, {4, 4})", //
        "{{5,5}}");
    // strings
    check("Nearest({\"cat\", \"cut\", \"dog\"}, {\"cot\", \"dig\"})", //
        "{{cat,cut},{dog}}");
    // no query points; nested lists of query points
    check("Nearest({4, 9, 15}, {})", //
        "{}");
    check("Nearest({4, 9, 15}, {{5, 14}, {10}})", //
        "{{{4},{15}},{{9}}}");
  }

  @Test
  public void testAssociationGivesKeys() {
    check("Nearest(<|u -> 4, v -> 9, w -> 15|>, 13)", //
        "{w}");
    check("Nearest(<|u -> 4, v -> 9, w -> 15|>, {5, 10})", //
        "{{u},{v}}");
    // an association has no values or properties
    check("Nearest(<|u -> 4, v -> 9, w -> 15|> -> \"Index\", 8)", //
        "Nearest(<|u->4,v->9,w->15|>->Index,8)");
    check("Nearest(<|u -> 4, v -> 9, w -> 15|> -> Automatic, 5)", //
        "Nearest(<|u->4,v->9,w->15|>->Automatic,5)");
  }

  @Test
  public void testInvalidData() {
    // the dimensions of the elements and the point differ
    check("Nearest({{2, 3}, {5, 1}}, {1, 2, 3})", //
        "Nearest({{2,3},{5,1}},{1,2,3})");
    // no real distance
    check("Nearest({4, 9, 15}, {y, 8})", //
        "Nearest({4,9,15},{y,8})");
    // elements of different shapes
    check("Nearest({4, {9, 15}}, 5)", //
        "Nearest({4,{9,15}},5)");
    check("Nearest({{2, 3}, {4}}, {4})", //
        "Nearest({{2,3},{4}},{4})");
    // other heads are no data
    check("Nearest(g(2, 8), 5)", //
        "Nearest(g(2,8),5)");
    // a symbolic query point has no real distance; Norm stays unevaluated
    check("Nearest({4, 9, 15}, {5, y})", //
        "Nearest({4,9,15},{5,y})");
    check("Norm(y - 3)", //
        "Norm(-3+y)");
    // one point of the wrong shape in a list of query points
    check("Nearest({{2, 3}, {6, 6}}, {{1, 1}, {1, 2, 3}})", //
        "Nearest({{2,3},{6,6}},{{1,1},{1,2,3}})");
    // empty or differently shaped query points
    check("Nearest({4, 9, 15}, {{5, 14}, {}})", //
        "Nearest({4,9,15},{{5,14},{}})");
    check("Nearest({{2, 3}, {6, 6}}, {{{1, 3}}, {}})", //
        "Nearest({{2,3},{6,6}},{{{1,3}},{}})");
    // no values
    check("Nearest({4, 9, 15} -> {}, 5)", //
        "Nearest({4,9,15}->{},5)");
  }

  @Test
  public void testQueryPointsWithDistanceFunction() {
    check("Nearest({{1, 1}, {4, 0}, {6, 5}} -> \"Index\", {{1, 1}, {4, 0}}, 2, "
        + "DistanceFunction -> ChessboardDistance)", //
        "{{1,2},{2,1}}");
    check("nf = Nearest({{0., 1.}, {2., 2.}, {5., 0.}} -> {\"Index\", \"Distance\"}, "
        + "DistanceFunction -> ManhattanDistance); nf({{0., 0.}, {5., 1.}}, 2)", //
        "{{{1,1.0},{2,4.0}},{{3,1.0},{2,4.0}}}");
  }

  @Test
  public void testProperties() {
    check("Nearest({{1, 1}, {4, 0}, {6, 5}} -> \"Index\", {{0, 0}, {6, 4}})", //
        "{{1},{3}}");
    // numeric distances are approximate numbers, edit distances of strings integers
    check("Nearest({3, 8, 20} -> \"Distance\", 10)", //
        "{2.0}");
    check("Nearest({{0, 0}, {3, 1}} -> \"Distance\", {1, 1})", //
        "{1.41421}");
    check("Nearest({4, 9, 15} -> {\"Index\", \"Distance\"}, 6, {All, 4})", //
        "{{1,2.0},{2,3.0}}");
    check("Nearest({\"ab\", \"xyz\"} -> \"Distance\", \"ac\")", //
        "{1}");
    check("Nearest({\"ab\", \"xyz\"} -> \"Distance\", \"ac\", DistanceFunction -> EditDistance)", //
        "{1}");
    check("Nearest({3, 9, 14} -> \"Distance\", 5, DistanceFunction -> (Abs(#1 - #2) &))", //
        "{2}");
    check("Nearest({{0, 0}, {3, 1}} -> \"Distance\", {0, 1}, DistanceFunction -> EuclideanDistance)", //
        "{1.0}");
    // other named distance functions keep exact distances
    check("Nearest({{0, 0}, {2, 1}} -> \"Distance\", {0, 1}, "
        + "DistanceFunction -> SquaredEuclideanDistance)", //
        "{1}");
    // complex data keeps exact distances
    check("Nearest({2 + I, 5} -> \"Distance\", 3)", //
        "{Sqrt(2)}");
    // exact data which isn't made of machine numbers keeps exact distances
    check("Nearest({1/3, 9/2} -> \"Distance\", 1)", //
        "{2/3}");
    // arbitrary precision distances keep their precision
    check("Precision(First(Nearest({0.25`30, 3.5`30} -> \"Distance\", 1))) > 25", //
        "True");
    // quantities have comparable distances
    check("Nearest({Quantity(2, \"Meters\"), Quantity(7, \"Meters\")}, Quantity(6, \"Meters\"))", //
        "{Quantity(7,\"Meters\")}");
    check("Nearest({Quantity(2, \"Meters\"), Quantity(7, \"Meters\")} -> \"Distance\", "
        + "Quantity(6, \"Meters\"))", //
        "{Quantity(1.0,\"Meters\")}");
    check("Nearest({3, 8, 20} -> {\"Element\", \"Index\"}, 12, 2)", //
        "{{8,2},{20,3}}");
    check("Nearest({\"cat\", \"cut\", \"dog\"} -> \"Index\", \"dog\")", //
        "{3}");
    check("Nearest({3, 8, 20} -> \"Bogus\", 10)", //
        "Nearest({3,8,20}->Bogus,10)");
  }

  @Test
  public void testGrowthRules() {
    // one dimension, 3 cells: a 0 cell with two 1 neighbours grows
    check("CellularAutomaton(<|\"GrowthCases\" -> {2}|>, {{1, 0, 1}, 0}, 2)", //
        "{{1,0,1},{1,1,1},{1,1,1}}");
    // a 1 cell with one 1 neighbour decays, a 0 cell with one grows; cyclic
    check("CellularAutomaton(<|\"GrowthDecayCases\" -> {{1}, {1}}|>, {0, 1, 1, 0, 0, 0}, 2)", //
        "{{0,1,1,0,0,0},{1,0,0,1,0,0},{1,1,1,1,1,1}}");
    // two dimensions, 9 cells: the 2x2 block survives
    check("CellularAutomaton(<|\"Dimension\" -> 2, \"GrowthSurvivalCases\" -> {{3}, {2, 3}}|>, "
        + "{{{1, 1}, {1, 1}}, 0}, {{{2}}})", //
        "{{1,1},{1,1}}");
    // two dimensions, 5 cells: the corners with two orthogonal neighbours grow
    check("CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> 5, \"GrowthCases\" -> {2}|>, "
        + "{{{1, 0}, {0, 1}}, 0}, {{{1}}})", //
        "{{1,1},{1,1}}");
    // counts above the number of neighbours, unknown neighbourhoods
    check("CellularAutomaton(<|\"GrowthCases\" -> {5}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthCases->{5}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"Neighborhood\" -> 7, \"GrowthCases\" -> {1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|Neighborhood->7,GrowthCases->{1}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"GrowthCases\" -> {4}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthCases->{4}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"Neighborhood\" -> \"Hexagonal\", \"GrowthCases\" -> {1}|>, "
        + "{{1}, 0}, 1)", //
        "CellularAutomaton(<|Neighborhood->Hexagonal,GrowthCases->{1}|>,{{1},0},1)");
    // a neighbourhood array is valid, but not supported
    check("CellularAutomaton(<|\"Neighborhood\" -> {1, 1, 1}, \"GrowthCases\" -> {1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|Neighborhood->{1,1,1},GrowthCases->{1}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"GrowthSurvivalCases\" -> {{5}, {7}}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthSurvivalCases->{{5},{7}}|>,{{1},0},1)");
    // repeated or negative counts, a single list for a pair
    check("CellularAutomaton(<|\"GrowthCases\" -> {2, 2}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthCases->{2,2}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"GrowthCases\" -> {-1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthCases->{-1}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"GrowthDecayCases\" -> {{1}, {0, 0}}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthDecayCases->{{1},{0,0}}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"GrowthSurvivalCases\" -> {1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|GrowthSurvivalCases->{1}|>,{{1},0},1)");
    // All: a 1 cell survives, or decays, for every count
    check("CellularAutomaton(<|\"GrowthSurvivalCases\" -> {{2}, All}|>, {{1, 0, 1}, 0}, 1)", //
        "{{1,0,1},{1,1,1}}");
    check("CellularAutomaton(<|\"GrowthDecayCases\" -> {{2}, All}|>, {{1, 0, 1}, 0}, 1)", //
        "{{1,0,1},{0,1,0}}");
    // 5 and 9 cell neighbourhoods are two-dimensional
    check("CellularAutomaton(<|\"Neighborhood\" -> 5, \"GrowthCases\" -> {1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|Neighborhood->5,GrowthCases->{1}|>,{{1},0},1)");
    check("CellularAutomaton(<|\"Neighborhood\" -> 5, \"GrowthCases\" -> {1}|>, {{{1}}, 0}, {{{1}}}) == "
        + "CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> 5, \"GrowthCases\" -> {1}|>, "
        + "{{{1}}, 0}, {{{1}}})", //
        "True");
    check("CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> 25, \"GrowthCases\" -> {1}|>, "
        + "{{{1}}, 0}, 1)", //
        "CellularAutomaton(<|Dimension->2,Neighborhood->25,GrowthCases->{1}|>,{{{1}},0},1)");
    // only one rule key
    check("CellularAutomaton(<|\"TotalisticCode\" -> 3, \"GrowthCases\" -> {1}|>, {{1}, 0}, 1)", //
        "CellularAutomaton(<|TotalisticCode->3,GrowthCases->{1}|>,{{1},0},1)");
  }

  @Test
  public void testNamedNeighborhoods() {
    // "VonNeumann" is the 5 cell neighbourhood, "Moore" the 9 cell one
    check("CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> \"VonNeumann\", "
        + "\"GrowthCases\" -> {1}|>, {{{1}}, 0}, {{{1}}}) == "
        + "CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> 5, "
        + "\"GrowthCases\" -> {1}|>, {{{1}}, 0}, {{{1}}})", //
        "True");
    check("CellularAutomaton(<|\"Dimension\" -> 2, \"Neighborhood\" -> \"Moore\", "
        + "\"GrowthCases\" -> {3}|>, {{{1, 1}, {1, 0}}, 0}, {{{1}}})", //
        "{{1,1},{1,1}}");
  }

  @Test
  public void testCodeAssociations() {
    // a 1 for the neighbourhood sums 1 and 2
    check("CellularAutomaton(<|\"TotalisticCode\" -> 6|>, {{1}, 0}, 2)", //
        "{{0,0,1,0,0},{0,1,1,1,0},{1,1,0,1,1}}");
    // birth with 3, survival with 2 or 3 neighbours on the 9 cell neighbourhood: a still block
    check("CellularAutomaton(<|\"OuterTotalisticCode\" -> 224, \"Dimension\" -> 2|>, "
        + "{{{1, 1}, {1, 1}}, 0}, {{{3}}})", //
        "{{1,1},{1,1}}");
  }

  @Test
  public void testRuleNumberRange() {
    // the sums 0..3 of three cells with weight 1 select 4 digits: the largest rule number is 15
    check("CellularAutomaton({70, {2, {1, 1, 1}}, 1}, {{1}, 0}, 1)", //
        "CellularAutomaton({70,{2,{1,1,1}},1},{{1},0},1)");
    check("CellularAutomaton({20, {2, 1}, 1}, {{1}, 0}, 1)", //
        "CellularAutomaton({20,{2,1},1},{{1},0},1)");
    // with two preceding steps the weights are a 2x3 array, the sums 0..6 select 7 digits: the
    // largest rule number is 127
    check("CellularAutomaton({90, {2, {{1, 1, 1}, {1, 1, 1}}}, 1, 2}, {{1, 0, 0}, {0, 1, 1}}, 2)", //
        "{{0,1,1},{1,1,1},{0,0,0}}");
    check("CellularAutomaton({200, {2, {{1, 1, 1}, {1, 1, 1}}}, 1, 2}, {{1, 0, 0}, {0, 1, 1}}, 2)", //
        "CellularAutomaton({200,{2,{{1,1,1},{1,1,1}}},1,2},{{1,0,0},{0,1,1}},2)");
    check("CellularAutomaton({90, {2, {1, 1, 1}}, 1, 2}, {{1, 0, 0}, {0, 1, 1}}, 2)", //
        "CellularAutomaton({90,{2,{1,1,1}},1,2},{{1,0,0},{0,1,1}},2)");
    check("CellularAutomaton({100, {2, 1}, 1, 2}, {{0, 1, 0}, {1, 1, 0}}, 1)", //
        "{{1,1,0},{0,0,0}}");
    // two dimensions: the weights of a rule of order 2 are a 2x3x3 array
    check("CellularAutomaton({20, {2, {{{1, 1, 1}, {1, 1, 1}, {1, 1, 1}}, "
        + "{{1, 1, 1}, {1, 1, 1}, {1, 1, 1}}}}, {1, 1}, 2}, {{{{1}}, {{0}}}, 0}, 1)", //
        "{{{0}},{{0}}}");
    check("CellularAutomaton({20, {2, {{1, 1, 1}, {1, 1, 1}, {1, 1, 1}}}, {1, 1}, 2}, "
        + "{{{{1}}, {{0}}}, 0}, 1)", //
        "CellularAutomaton({20,{2,{{1,1,1},{1,1,1},{1,1,1}}},{1,1},2},{{{{1}},{{0}}},0},1)");
    // cell values outside 0..k-1
    check("CellularAutomaton({224, {2, {{2, 2, 2}, {2, 1, 2}, {2, 2, 2}}}, {1, 1}}, "
        + "{{{3, 0}, {1, 1}}, 0}, 1)", //
        "CellularAutomaton({224,{2,{{2,2,2},{2,1,2},{2,2,2}}},{1,1}},{{{3,0},{1,1}},0},1)");
    check("CellularAutomaton({110, 2, 1}, {{1, 2, 0}, 0}, 1)", //
        "CellularAutomaton({110,2,1},{{1,2,0},0},1)");
    // the cells of a rule in two dimensions are a matrix
    check("CellularAutomaton({224, {2, {{2, 2, 2}, {2, 1, 2}, {2, 2, 2}}}, {1, 1}}, "
        + "{{{{1}}}}, 1)", //
        "CellularAutomaton({224,{2,{{2,2,2},{2,1,2},{2,2,2}}},{1,1}},{{{{1}}}},1)");
  }
}
