package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Position patterns of sparse vectors, trigonometric systems, systems of which only some unknowns
 * are asked for, exact bin widths and related solver and formatting cases.
 */
public class TrigSystemSparsePatternTest extends ExprEvaluatorTestCase {

  @Test
  public void testSparseArrayScalarPositionPattern() {
    check("Normal(SparseArray(i_/;Mod(i,3)==0 -> i, {7}))", //
        "{0,0,3,0,0,6,0}");
    check("Normal(SparseArray(i_?OddQ :> i^3, {5}))", //
        "{1,0,27,0,125}");
    check("Normal(SparseArray({i_/;i<3 -> b}, 4))", //
        "{b,b,0,0}");
    check("Normal(SparseArray(i_ -> i^2, 4))", //
        "{1,4,9,16}");
    check("Normal(SparseArray({i_}/;i>2 -> i, {4}))", //
        "{0,0,3,4}");
    check("Normal(SparseArray({j_,k_} :> 10*j+k, {2,3}))", //
        "{{11,12,13},{21,22,23}}");
    // every position keeps its own indices
    check("Normal(SparseArray(p_ -> h(p), {2,2}))", //
        "{{h({1,1}),h({1,2})},{h({2,1}),h({2,2})}}");
    // a scalar dimension and a pattern which isn't a list: a vector, which {j_,k_} doesn't match
    check("Normal(SparseArray({j_,k_}/;j<k -> b, 2))", //
        "{0,0}");
  }

  @Test
  public void testSparseArrayListPositionPattern() {
    // patterns which only match the position written as a list
    check("Normal(SparseArray({{2}|{4} -> 5}, {4}))", //
        "{0,5,0,5}");
    check("Normal(SparseArray(q_List -> 10*First(q), {3}))", //
        "{10,20,30}");
    check("Normal(SparseArray({({k_}/;k>2)|{1} -> b}, 4))", //
        "{b,0,b,b}");
    check("Normal(SparseArray({2|3 -> b}, {4}))", //
        "{0,b,b,0}");
  }

  @Test
  public void testRaggedListWithSparseArray() {
    check("{{1,2},{3}} * SparseArray({1->1}, 2)", //
        "{{1,2},{0}}");
    check("{{1,2},{3}} + SparseArray({1->1}, 2)", //
        "{{2,3},{3}}");
    check("{u,{v,w}} * SparseArray({1->2}, 2)", //
        "{2*u,{0,0}}");
  }

  @Test
  public void testSparseArrayProductKeepsBackground() {
    check("SparseArray({{2,1}->3}, {2,2}) * {{1.5,2.5},{3.5,4.5}} // InputForm", //
        "SparseArray(Automatic,{2,2},0,{1,{{0,0,1},{{1}}},{10.5`}})");
    check("Normal({a,b,c} * SparseArray({3->2}, 3))", //
        "{0,0,2*c}");
    check("SparseArray({1->2,2->3}, 3) * SparseArray({2->5}, 3) // InputForm", //
        "SparseArray(Automatic,{3},0,{1,{{0,2},{{1},{2}}},{0,15}})");
    // a zero of the sparse array is a zero of the product, whatever the list holds there
    check("Normal({Infinity,1} * SparseArray({2->5}, 2))", //
        "{0,5}");
    check("{0,0,4} * SparseArray({1->1.5,2->2.5,3->3.5}, 3) // InputForm", //
        "SparseArray(Automatic,{3},0,{1,{{0,1},{{3}}},{14.0`}})");
    // a sum with a dense list is dense
    check("SparseArray({3->7}, 3) + {1.5,2.5,3.5} // InputForm", //
        "{1.5`,2.5`,10.5`}");
  }

  @Test
  public void testNSolveTrigonometricSystem() {
    check("NSolve({Sin(x)==1/2, Cos(y)==-1/2}, {x,y})", //
        "{{x->2.61799,y->-2.0944},{x->2.61799,y->2.0944},{x->0.523599,y->-2.0944},{x->0.523599,y->2.0944}}");
    check("NSolve({Cos(u)+Cos(v)==1, Sin(u)==Sin(v)}, {u,v})", //
        "{{u->-1.0472,v->-1.0472},{u->1.0472,v->1.0472}}");
    check("NSolve({Cos(x)==3+Cos(y), Sin(x)==Sin(y)}, {x,y}, Reals)", //
        "{}");
    check("Length(NSolve({Cos(x)==3+Cos(y), Sin(x)==Sin(y)/2}, {x,y}))", //
        "4");
    check("Max(Abs({Cos(p)-1/5-Cos(q)/2, Sin(p)-1/10-Sin(q)/2} /. " //
        + "NSolve({Cos(p)==1/5+Cos(q)/2, Sin(p)==1/10+Sin(q)/2}, {p,q}))) < 10^(-9)", //
        "True");
  }

  @Test
  public void testNSolveContinuumOfAngles() {
    // every pair of equal angles is a solution: no single point stands for them
    check("NSolve({Cos(p)==Cos(q), Sin(p)==Sin(q)}, {p,q})", //
        "NSolve({Cos(p)==Cos(q),Sin(p)==Sin(q)},{p,q})");
    check("NSolve({Cos(p)==-Cos(q), Sin(p)==-Sin(q)}, {p,q}, Reals)", //
        "NSolve({Cos(p)==-Cos(q),Sin(p)==-Sin(q)},{p,q},Reals)");
  }

  @Test
  public void testNSolveOneAngle() {
    // the angles next to 0
    check("NSolve(Cos(t)==-1/2, t, MaxRoots->2)", //
        "{{t->2.0944},{t->-2.0944}}");
    check("NSolve(Sin(t)^2==3/4, t, MaxRoots->4)", //
        "{{t->1.0472},{t->-1.0472},{t->2.0944},{t->-2.0944}}");
  }

  @Test
  public void testNSolveLargeCosine() {
    // two roots of opposite imaginary parts, neither lost by cancellation
    check("Sort(Sign(Im(t /. NSolve(Cos(t)==3*10^8, t, MaxRoots->2))))", //
        "{-1,1}");
    check("Max(Abs(Abs(Im(t /. NSolve(Cos(t)==3*10^7, t))) - Log(6.0*10^7))) < 10^(-9)", //
        "True");
    check("Sort(Sign(Im(t /. NSolve(Sin(t)==-4*10^8, t, MaxRoots->2))))", //
        "{-1,1}");
    // the real part of the principal angle is Pi, not -Pi
    check("Round(1000*Re(t /. NSolve(Cos(t)==-3*10^8, t, MaxRoots->2)))", //
        "{3142,3142}");
  }

  @Test
  public void testSparseArrayProductWithInfiniteScalar() {
    check("Normal({1,2} * SparseArray({1->3}, 2) * ComplexInfinity)", //
        "{ComplexInfinity,Indeterminate}");
    check("Normal({4,5} * SparseArray({2->3}, 2) * Infinity)", //
        "{Indeterminate,Infinity}");
  }

  @Test
  public void testTogetherKeepsOtherArguments() {
    check("Together(Hold(Sqrt(9+9*y)))", //
        "Hold(Sqrt(9+9*y))");
    check("Together(h(Sqrt(9+9*y))+1)", //
        "1+h(Sqrt(9+9*y))");
  }

  @Test
  public void testInverseZTransformRepeatedNumericPoles() {
    // nothing of a half transformed answer is returned
    check("Head(InverseZTransform(1/Expand((z^2-0.6*z+0.34)^2), z, n))", //
        "InverseZTransform");
    check("Head(InverseZTransform(2.0/(z^2+0.36)^2, z, n))", //
        "InverseZTransform");
    // a repeated real pole beside a simple one resolves completely
    check("Chop(Table(Evaluate(InverseZTransform(2.5*z/((z-1)^2*(z-3)), z, n)), {n,0,4}))", //
        "{0,0,2.5,12.5,45.0}");
  }

  @Test
  public void testRequestedSubsetOfOdeSystem() {
    check("Round(10000*NDSolveValue({u'(t)==w(t), w'(t)==-u(t), u(0)==0, w(0)==1}, u, " //
        + "{t,0,1})[1.0])", //
        "8415");
    check("NDSolve({u'(t)==w(t), w'(t)==-u(t), u(0)==0, w(0)==1}, w, {t,0,1})", //
        "{{w->InterpolatingFunction({{0.0,1.0}},<>)}}");
    check("pf=ParametricNDSolve({p'(t)==-k*p(t), p(0)==2, q'(t)==p(t), q(0)==0}, {p,q}, " //
        + "{t,0,1}, {k}); {pp,qq}={p,q}/.pf; Round(10000*{pp(1.0)[1.0], qq(1.0)[1.0]})", //
        "{7358,12642}");
  }

  @Test
  public void testBinCountsExactWidth() {
    check("BinCounts({2,3,5}, 1/2)", //
        "{0,1,0,1,0,0,0,1}");
    check("BinCounts({-3,-1,4}, 2)", //
        "{1,1,0,0,1}");
    check("BinCounts({2,7}, Sqrt(3))", //
        "{1,0,0,1}");
    check("BinCounts({5,6})", //
        "{0,1,1}");
    // with machine numbers the bounds are the rounded multiples of the width
    check("BinCounts({0.6, 0.9}, 1/5)", //
        "{1,0,1}");
    check("BinCounts({0.6, 0.9}, 0.2)", //
        "{1,0,1}");
    check("Check(BinCounts({1,2}, w), failed)", //
        "failed");
  }

  @Test
  public void testDetOfConstantRadicalMatrix() {
    check("r(t_):={{Cos(t),-Sin(t)},{Sin(t),Cos(t)}};" //
        + "p(k_):={Cos(2*Pi*k/19), Sin(2*Pi*k/19)};" //
        + "d(t_,a_,b_):=r(t).Normalize(p(a)-p(b));" //
        + "m={r(Pi/3).d(2*Pi/3, 4, 5), d(-Pi/3, 5, 4)};" //
        + "Abs(N(Det(m)) - N(m[[1,1]]*m[[2,2]]-m[[1,2]]*m[[2,1]])) < 10^(-12)", //
        "True");
    // the last row is the first one with rationalized denominators
    check("Det({{1/(1+Sqrt(2)), 1/(2+Sqrt(3)), 1/(1+Sqrt(5)), 1/(3+Sqrt(7))}," //
        + " {1/(2+Sqrt(5)), 1/(1+Sqrt(7)), 1/(3+Sqrt(2)), 1/(1+Sqrt(3))}," //
        + " {1/(3+Sqrt(3)), 1/(2+Sqrt(2)), 1/(2+Sqrt(7)), 1/(4+Sqrt(5))}," //
        + " {Sqrt(2)-1, 2-Sqrt(3), (Sqrt(5)-1)/4, (3-Sqrt(7))/2}})", //
        "0");
  }

  @Test
  public void testInverseZTransformDelaysAndNumericPoles() {
    check("InverseZTransform(z^(-4), z, n)", //
        "DiscreteDelta(-4+n)");
    check("InverseZTransform((3*z+5)/z^2, z, n)", //
        "5*DiscreteDelta(-2+n)+3*DiscreteDelta(-1+n)");
    check("InverseZTransform((0.5+2/z)/(1+0.5/z), z, n)", //
        "-3.5*(-0.5)^n+4.0*DiscreteDelta(n)");
    check("Chop(Table(Evaluate(InverseZTransform(1.0/((z-0.2)*(z-0.4)), z, n)), {n,0,4}))", //
        "{0,0,1.0,0.6,0.28}");
  }

  @Test
  public void testNMaximizeSingularAtFixedStarts() {
    // -1/2 - Log(Sqrt(3200)) at t == Sqrt(3200)
    check("Round(1000*NMaximize({Log(Exp(-1600/t^2)/t), t>0}, t)[[1]])", //
        "-4535");
  }

  @Test
  public void testTogetherRadicalContent() {
    check("Together(Sqrt(9*y+9)+x)", //
        "x+3*Sqrt(1+y)");
    check("Together(Sqrt(25*a+25*b))", //
        "5*Sqrt(a+b)");
    check("Together(Sqrt(3*y+3)+x)", //
        "x+Sqrt(3)*Sqrt(1+y)");
    check("Together(u/Sqrt(y+2)+v/Sqrt(y+2))", //
        "(u+v)/Sqrt(2+y)");
    check("Together(u/Sqrt(9*y+18)+v/Sqrt(y+2))", //
        "(u+3*v)/(3*Sqrt(2+y))");
    check("Together(1/Sqrt(-16-16*a)+b)", //
        "(1+4*Sqrt(-1-a)*b)/(4*Sqrt(-1-a))");
  }

  @Test
  public void testBoxesOfOperatorHead() {
    check("ToBoxes((p+q)[r])", //
        "RowBox({RowBox({(,RowBox({p,+,q}),)}),[,r,]})");
    check("ToBoxes(f(a)[b])", //
        "RowBox({RowBox({f,[,a,]}),[,b,]})");
  }

  @Test
  public void testDisplayFormBoxesAndEmptyScript() {
    check("ToBoxes(DisplayForm(SubscriptBox(\"u\", 1+v)))", //
        "TagBox(SubscriptBox(u,RowBox({1,+,v})),DisplayForm)");
    // the rows of a grid stay lists of cells
    check("ToBoxes(DisplayForm(GridBox({{\"a\",\"b\"},{\"c\",SqrtBox(\"d\")}})))", //
        "TagBox(GridBox({{a,b},{c,SqrtBox(d)}}),DisplayForm)");
    // a function whose name ends like a box head
    check("ToBoxes(DisplayForm(UnitBox(s+1)))", //
        "TagBox(RowBox({UnitBox,[,RowBox({1,+,s}),]}),DisplayForm)");
    check("q \\!\\(\\*SubscriptBox[\\(T\\), \\(\\)]\\) // FullForm", //
        "Times(q, Subscript(T, Null))");
  }

  @Test
  public void testNumericArrayIsNoScalar() {
    check("Map(f, NumericArray({4,5}, \"Integer16\")) // Head", //
        "Map");
    check("({1,2} + NumericArray({4,5,6}, \"Integer16\")) // Head", //
        "Plus");
  }

  @Test
  public void testScientificFormDigitsAndFraction() {
    check("ToString(ScientificForm(52813.9, {2,4}))", //
        "        4\n5.3 × 10");
    check("ToString(ScientificForm(0.000731852, {3,5}))", //
        "         -4\n7.32 × 10");
  }

  @Test
  public void testBoxEscapeAfterFactorAndSpanMarks() {
    check("{k \\!\\(\\*SuperscriptBox[\\(m\\), \\(2\\)]\\)}", //
        "{k*m^2}");
    check("{\\[SpanFromAbove], \\[SpanFromBoth], \\[SpanFromLeft]}", //
        "{SpanFromAbove,SpanFromBoth,SpanFromLeft}");
  }

  @Test
  public void testPlotNumericArrayAndShowLabeled() {
    check("Head(ListPlot(NumericArray({4,1,3}, \"Integer16\")))", //
        "Graphics");
    check("Head /@ {Show(Labeled(Graphics(Circle()), c))," //
        + " Show(Labeled(Graphics(Circle()), c), Frame->True)[[1]]}", //
        "{Labeled,Graphics}");
  }
}
