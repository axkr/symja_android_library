package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Pattern objects taken apart as normal expressions, options given as mixed rules and lists,
 * associations in the set predicates and other edge cases of structural functions.
 */
public class StructuralEdgeCasesTest extends ExprEvaluatorTestCase {

  /** A pattern object has the parts of its FullForm. */
  @Test
  public void testPatternObjectParts() {
    check("First(_Real)", //
        "Real");
    check("Last(y_Real)", //
        "_Real");
    check("Apply(g, y_)", //
        "g(y,_)");
    check("Apply(g, _Real)", //
        "g(Real)");
    check("Apply(Hold, y__)", //
        "Hold(y,__)");
    check("Sort(y_)", //
        "y_");
    check("Prepend(_, 7)", //
        "_7");
    check("Rest(y_Real)", //
        "Pattern(_Real)");
    // a pattern argument of Apply at a level is left alone
    check("Apply(g, {y_}, {1})", //
        "{g(y,_)}");
    check("Apply(h, {u, z__}, {1})", //
        "{u,h(z,__)}");
    check("Reverse(z_Integer)", //
        "_Integer:z");
    check("Map(h, z_)", //
        "h(z):h(_)");
    // the pattern object itself is a normal expression at level 0 too
    check("Apply(g, y_, {0})", //
        "g(y,_)");
  }

  /** The first rule of an option is its value, also in a list of rules after a rule. */
  @Test
  public void testOptionsPatternFirstRuleWins() {
    check("opt(z_, OptionsPattern({p -> 10, q -> 20})) := {OptionValue(p), OptionValue(q)}", //
        "");
    check("opt(0, p -> 1, {p -> 2, q -> 3})", //
        "{1,3}");
    check("opt(0, {q -> 4, q -> 5}, p -> 6)", //
        "{6,4}");
    check("opt(0, {{p -> 7}}, {q -> 8})", //
        "{7,8}");
    check("opt(0)", //
        "{10,20}");
  }

  /** An association stands for its values in the set predicates. */
  @Test
  public void testSetPredicatesWithAssociations() {
    check("DisjointQ({2}, <|u -> 2|>)", //
        "False");
    check("DisjointQ({2}, <|u -> 3|>)", //
        "True");
    check("IntersectingQ(<|u -> 1, v -> 4|>, {4, 5})", //
        "True");
    check("ContainsAny({2}, <|u -> 2|>)", //
        "True");
  }

  @Test
  public void testTensorSymmetryWithoutExchangeableSlots() {
    check("TensorSymmetry(7)", //
        "{}");
    check("TensorSymmetry({a, b, c, d})", //
        "{}");
    check("TensorSymmetry({{1, 2}, {3, 4}, {5, 6}})", //
        "{}");
    check("TensorSymmetry({{1, 2}, {2, 1}})", //
        "Symmetric({1,2})");
    // no two of the three slots can be exchanged
    check("TensorSymmetry(Array(#1 + 2*#2 + 5*#3 &, {2, 2, 2}))", //
        "{}");
    check("TensorSymmetry(Array(#1^2 + 3*#2 &, {2, 3, 2}))", //
        "{}");
    // the first two slots are exchangeable
    check("TensorSymmetry(Array(#1 + #2 + 5*#3 &, {2, 2, 2}))", //
        "TensorSymmetry({{{7,12},{8,13}},{{8,13},{9,14}}})");
  }

  @Test
  public void testTensorTransposeDefaults() {
    check("TensorTranspose(t)", //
        "TensorTranspose(t,{2,1})");
    check("TensorTranspose(g(t), {1, 2, 3})", //
        "g(t)");
    check("TensorTranspose({{1, 2}, {3, 4}})", //
        "{{1,3},{2,4}}");
    // a vector has no two slots to exchange, and {1,2} is no permutation of its one slot
    check("TensorTranspose({1, 2, 3})", //
        "TensorTranspose({1,2,3})");
    check("TensorTranspose({1, 2, 3}, {1, 2})", //
        "TensorTranspose({1,2,3},{1,2})");
  }

  @Test
  public void testAroundOfInfiniteValues() {
    check("Around(-I*Infinity, {1, 3})", //
        "-I*Infinity");
    check("Around(Infinity, 0.5)", //
        "Infinity");
    check("Around(Indeterminate, 2)", //
        "Indeterminate");
  }

  @Test
  public void testFromCoefficientRulesThreadsOnlyOverRuleLists() {
    check("FromCoefficientRules({t}, u)", //
        "FromCoefficientRules({t},u)");
    check("FromCoefficientRules({{{2} -> 5}, {{1} -> 3}}, u)", //
        "{5*u^2,3*u}");
  }

  @Test
  public void testEntropyOfSparseArray() {
    check("Entropy(SparseArray({3 -> 1}, 3))", //
        "2/3*Log(3/2)+Log(3)/3");
    check("Entropy(SparseArray({1 -> 4}))", //
        "0");
    // the elements are counted without the dense list
    check("Entropy(SparseArray({1 -> 1}, {10^9}))", //
        "999999999/1000000000*Log(1000000000/999999999)+Log(1000000000)/1000000000");
    check("Entropy(2, SparseArray({1 -> a, 4 -> a}, 6, b)) - Entropy(2, {a, b, b, a, b, b})", //
        "0");
  }

  /** A complex argument is outside the domain of HeavisidePi. */
  @Test
  public void testHeavisidePiComplexArgument() {
    check("HeavisidePi(2*I)", //
        "HeavisidePi(I*2)");
    check("HeavisidePi(1/3)", //
        "1");
    check("HeavisidePi(-3/2)", //
        "0");
    // the complex argument isn't split off as a factor
    check("HeavisidePi(3*I, t)", //
        "HeavisidePi(I*3,t)");
    check("HeavisidePi(1/3, t)", //
        "HeavisidePi(t)");
  }

  @Test
  public void testStandardFormsOfDistributionsAndProcesses() {
    check("{GumbelDistribution(), MoyalDistribution(), SechDistribution()}", //
        "{GumbelDistribution(0,1),MoyalDistribution(0,1),SechDistribution(0,1)}");
    check("{LogisticDistribution(), CauchyDistribution(), LaplaceDistribution()}", //
        "{LogisticDistribution(0,1),CauchyDistribution(0,1),LaplaceDistribution(0,1)}");
    check("{WienerProcess(), GeometricBrownianMotionProcess()}", //
        "{WienerProcess(0,1),GeometricBrownianMotionProcess(0,1,1)}");
    check("Variance(LaplaceDistribution())", //
        "2");
  }

  @Test
  public void testInvalidArgumentsStayUnevaluated() {
    // SyntaxQ: String expected at position 1 in SyntaxQ(7).
    check("SyntaxQ(7)", //
        "SyntaxQ(7)");
    check("Contexts(7)", //
        "{}");
    // ExpandFileName: The specified argument, z, should be a valid string or File object.
    check("ExpandFileName(z)", //
        "$Failed");
    // SequencePosition: List or pattern matching a list expected at position 2 in ...
    check("SequencePosition({3, 4, 3}, 3)", //
        "SequencePosition({3,4,3},3)");
    check("SequencePosition({3, 4, 3}, {3})", //
        "{{1,1},{3,3}}");
    check("SequencePosition({3, 4, 3}, {3, _})", //
        "{{1,2}}");
    // Inactivate: Symbol or symbol pattern expected at position 2 in Inactivate(z,7).
    check("Inactivate(z, 7)", //
        "Inactivate(z,7)");
    // AsymptoticSolve: The third argument to AsymptoticSolve should be a list of three ...
    check("AsymptoticSolve(y == 1, y, {x, 0})", //
        "AsymptoticSolve(y==1,y,{x,0})");
  }

  @Test
  public void testFileSizeOfAList() {
    // FileSize: The specified argument, 7, should be a valid string or File object.
    check("FileSize({7, 8})", //
        "{FileSize(7),FileSize(8)}");
  }
}
