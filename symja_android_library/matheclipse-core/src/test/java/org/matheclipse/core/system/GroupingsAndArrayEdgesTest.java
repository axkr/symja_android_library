package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Trees with nodes of one argument or of several arities, overhangs of correlations, derived array
 * and list functions with unusual shapes.
 */
public class GroupingsAndArrayEdgesTest extends ExprEvaluatorTestCase {

  @Test
  public void testGroupingsOfSeveralArities() {
    check("Groupings({u},{g->1,h->2})", //
        "{u,g(u)}");
    check("Groupings({u,v},{g->1,h->2})", //
        "{h(u,v),g(h(u,v)),h(u,g(v)),g(h(u,g(v))),h(g(u),v),g(h(g(u),v)),h(g(u),g(v)),g(h(g(u),g(v)))}");
    check("Length(Groupings({u,v,w},{g->1,h->2}))", //
        "64");
    check("Groupings({u,v,w},{h->2,k->3})", //
        "{k(u,v,w),h(h(u,v),w),h(u,h(v,w))}");
    check("Groupings(3,{2,3})", //
        "{{1,2,3},{{1,2},3},{1,{2,3}}}");
    check("Groupings({u},{1})", //
        "{u,{u}}");
    check("Groupings({u,v},1)", //
        "{}");
    check("Groupings({u,v,w},2)", //
        "{{{u,v},w},{u,{v,w}}}");
    check("Groupings({},{g->1,h->2})", //
        "{}");
  }

  @Test
  public void testInvalidArities() {
    check("Groupings({u,v},{g->0})", //
        "Groupings({u,v},{g->0})");
    check("Groupings({u,v},0)", //
        "Groupings({u,v},0)");
  }

  @Test
  public void testTotalLevels() {
    check("Total({{1,2},{3,4}},{3})", //
        "{{1,2},{3,4}}");
    check("Total({5,6},{-3})", //
        "{5,6}");
    check("Total({5,6,7},Infinity,{})", //
        "18");
    check("Total({},{2})", //
        "0");
    check("Total({{1,2},{3,4}},{2})", //
        "{3,7}");
  }

  @Test
  public void testDistanceMatrixOfMixedRows() {
    check("DistanceMatrix({{u,2},{v,5}})", //
        "{{0,Sqrt(10)},{Sqrt(10),0}}");
    check("DistanceMatrix({{\"p\",2},{\"q\",5},{\"p\",3}})", //
        "{{0,Sqrt(10),1},{Sqrt(10),0,Sqrt(5)},{1,Sqrt(5),0}}");
    check("DistanceMatrix({{True,True,False},{True,False,True}})", //
        "{{0,2/3},{2/3,0}}");
    check("DistanceMatrix({True,False,True})", //
        "{{0,1,0},{1,0,1},{0,1,0}}");
    check("DistanceMatrix({{\"p\",\"s\"},{\"p\",4},{\"q\",\"s\"}})", //
        "{{0,1,1},{1,0,2},{1,2,0}}");
  }

  @Test
  public void testBlockMapHead() {
    check("BlockMap(f,h(1,2,3,4,5,6),3)", //
        "{f(h(1,2,3)),f(h(4,5,6))}");
    check("BlockMap(f,{1,2,3,4},2)", //
        "{f({1,2}),f({3,4})}");
  }

  @Test
  public void testSubsequences() {
    check("Subsequences({p,q,r},{2},2)", //
        "{{p,q},{q,r}}");
    check("Subsequences({p,q,r},{1},-2)", //
        "{{q},{r}}");
    check("Subsequences({p,q},{1},7)", //
        "Subsequences({p,q},{1},7)");
  }

  @Test
  public void testMapAtSpans() {
    check("MapAt(f,{p,q,r,s,t},5;;1;;-2)", //
        "{f(p),q,f(r),s,f(t)}");
    check("MapAt(f,{p,q,r,s,t},4;;3)", //
        "{p,q,r,s,t}");
    // Cannot take positions -2 through -4 in {p,q,r,s,t}.
    check("MapAt(f,{p,q,r,s,t},-2;;-4)", //
        "MapAt(f,{p,q,r,s,t},-2;;-4)");
    check("ReplaceAt({p,q,r},x_:>f(x),3;;1)", //
        "ReplaceAt({p,q,r},x_:>f(x),3;;1)");
    check("MapAt(f,{p,q,r,s,t},2;;All)", //
        "{p,f(q),f(r),f(s),f(t)}");
  }

  @Test
  public void testAdjacencyMatrixWithParallelEdges() {
    check("Variables({\"p\",t,True})", //
        "{p,t,True}");
    check("Variables({s==t,w})", //
        "{w}");
    check("Variables({s&&t,w})", //
        "{w}");
    check("Variables(<|p->q|>)", //
        "{<|p->q|>}");
  }

  @Test
  public void testMapAtSpanAgainstItsStep() {
    // Cannot take positions 1 through 4 in {r,s,t,u}.
    check("MapAt(g,{r,s,t,u},1;;4;;-1)", //
        "MapAt(g,{r,s,t,u},1;;4;;-1)");
    check("MapAt(g,{r,s,t,u},4;;2;;-1)", //
        "{r,g(s),g(t),g(u)}");
  }

  @Test
  public void testCoefficientArraysOfEquations() {
    check("Normal(CoefficientArrays({2*s+t==3,s-4*t==0}))", //
        "{{-3,0},{{2,1},{1,-4}}}");
  }

  @Test
  public void testContinuousWithInfiniteBounds() {
    check("FunctionContinuous(Clip(t,{1,Infinity}),t)", //
        "True");
    check("FunctionContinuous({Piecewise({{t^2,t>1}},Infinity),t>1},t)", //
        "True");
    check("FunctionContinuous({t,Infinity},t)", //
        "False");
  }
}
