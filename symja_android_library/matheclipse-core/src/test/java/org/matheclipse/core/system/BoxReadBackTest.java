package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Boxes made from an expression are read back as the same expression. */
public class BoxReadBackTest extends ExprEvaluatorTestCase {

  private static final String READ_BACK = "SetAttributes(same,HoldAllComplete); "
      + "same(e_):=MakeExpression(MakeBoxes(e),StandardForm)===HoldComplete(e); ";

  private static final String READ_BACK_TRADITIONAL =
      "back(e_):=ToExpression(ToBoxes(e,TraditionalForm))===e; ";

  @Test
  public void testGroupingOfEqualPrecedence() {
    check(READ_BACK + "{same((p->q)->r), same(p/.(q/.r)), same((p&&q)==r), same((p<q)==r), "
        + "same((u=v)=w), same(p==(q==r))}", //
        "{True,True,True,True,True,True}");
    check("MakeBoxes((p->q)->r)", //
        "RowBox({RowBox({(,RowBox({p,->,q}),)}),->,r})");
    // the arrow groups to the right by itself
    check("MakeBoxes(p->(q->r))", //
        "RowBox({p,->,RowBox({q,->,r})})");
  }

  @Test
  public void testOperandsOfPowerAndDerivative() {
    check(READ_BACK + "{same((k++)^2), same((p@@q)[r]), same((#+1&)[r]), same((-k)^n), "
        + "same((x/y)^n), same((p->q)^n), same(Derivative(1)[p+q])}", //
        "{True,True,True,True,True,True,True}");
  }

  @Test
  public void testPostfixPrefixAndApply() {
    check("{MakeBoxes(k++), MakeBoxes(--k), MakeBoxes(p@@q), MakeBoxes(#+1&), MakeBoxes(##2)}", //
        "{RowBox({k,++}),RowBox({--,k}),RowBox({p,@@,q}),RowBox({RowBox({#1,+,1}),&}),##2}");
    check(READ_BACK + "{same(k++), same(--k), same(p@@q), same(#1+1&), same(k=.), "
        + "same(p;q;), same(x_:0), same(x:(p|q)), same(s::usage), same(h/:p[h]:=q)}", //
        "{True,True,True,True,True,True,True,True,True,True}");
  }

  @Test
  public void testDerivativeOrders() {
    check("MakeBoxes(Derivative(1,2)[g])", //
        "SuperscriptBox(g,TagBox(RowBox({(,RowBox({1,,,2}),)}),Derivative),MultilineFunction->None)");
    check(READ_BACK + "{same(Derivative(1,2)[g][x,y]), same(Derivative(n)[g][x])}", //
        "{True,True}");
  }

  @Test
  public void testTraditionalFormIsReadBack() {
    check(READ_BACK_TRADITIONAL
        + "{back(Sin(x+y)/x), back(Tan(x)^2), back(g(u,v)), back(g'(u)), back(Log(u)*Cos(v)), "
        + "back(ArcTan(u)), back({{p,q},{r,s}})}", //
        "{True,True,True,True,True,True,True}");
    check("ToExpression(\"sin(u)+g(v,cos(w))\",TraditionalForm)", //
        "g(v,Cos(w))+Sin(u)");
    check("ToExpression(\"tan(u)\",TraditionalForm,Hold)", //
        "Hold(Tan(u))");
    // in StandardForm the parentheses stay a product
    check("MakeExpression(RowBox({\"g\",\"(\",\"u\",\")\"}),StandardForm)", //
        "HoldComplete(g*u)");
  }

  @Test
  public void testFormatDefinitionInBoxes() {
    check("Format(vec(u_,v_)):=AngleBracket(u,v)[1]; Head(ToBoxes(vec(3,4)))", //
        "InterpretationBox");
    check("Format(money(u_)):=Row({\"USD \",u}); "
        + "{ToBoxes(money(7))[[2]], ToExpression(ToBoxes(money(7)))}", //
        "{money(7),money(7)}");
  }

  @Test
  public void testAdjacentOperatorCharacters() {
    check(READ_BACK + "{same(p-(-q)), same(p-(--q)), same((p!)!), same(!(!p))}", //
        "{True,True,True,True}");
    check("MakeExpression(RowBox({\"p\",\"-\",RowBox({\"--\",\"q\"})}),StandardForm)"
        + "===HoldComplete(p-(--q))", //
        "True");
  }

  @Test
  public void testRepeatedIsNotEvaluatedWhileReading() {
    check("w=5; {Hold(w..), Hold(w...)}", //
        "{Hold(w..),Hold(w...)}");
    check("w=5; ToExpression(\"w..\",InputForm,Hold)", //
        "Hold(w..)");
    check("MatchQ({3,4,5},{_Integer..})", //
        "True");
  }

  @Test
  public void testRepeatedInHeldArguments() {
    check("SetAttributes(q,HoldAll); q({(3|4)..}):=yes; {q({3,4,3}),q({3,5})}", //
        "{yes,q({3,5})}");
    check("SetAttributes(r,HoldFirst); r(h({_,_}..)):=yes; r(h({u,v},{v,w}))", //
        "yes");
    check("SetAttributes(t,HoldAll); t({Repeated(_Integer,{2})}):=yes; {t({3,4}),t({3})}", //
        "{yes,t({3})}");
    check("{MatchQ(Hold({7,7}),Hold({7..})), MatchQ(Hold({7,8}),Hold({7..}))}", //
        "{True,False}");
    // the content of Verbatim and the test of a condition aren't patterns
    check("MatchQ(Hold({7..}),Verbatim(Hold({7..})))", //
        "True");
    check("Cases({{6,6},{6,7}},x:{y_,__}/;MatchQ(x,{y..}))", //
        "{{6,6}}");
  }

  @Test
  public void testOperatorsInPieces() {
    check("ToExpression(\"\\\\!\\\\(p -> q^\\\\(r == s\\\\)\\\\)\",StandardForm,Hold)", //
        "Hold(p->q^r==s)");
    check("MakeExpression(RowBox({\"p\",\":\",\"=\",\"q\"}),StandardForm)", //
        "HoldComplete(p:=q)");
    check("MakeExpression(RowBox({\"p\",\"=\",\"!\",\"=\",\"q\"}),StandardForm)", //
        "HoldComplete(p=!=q)");
    check("MakeExpression(RowBox({\"4\",\".\"}),StandardForm)", //
        "HoldComplete(4.0)");
    // the operator of a row of its own isn't continued
    check("MakeExpression(RowBox({RowBox({\"p\",\"!\"}),\"=\",\"q\"}),StandardForm)"
        + "===HoldComplete(Set(Factorial(p),q))", //
        "True");
  }

  @Test
  public void testTraditionalExponentMinusOne() {
    check("trad(name_):=MakeExpression(RowBox({SuperscriptBox(name,RowBox({\"-\",\"1\"})),"
        + "\"(\",\"u\",\")\"}),TraditionalForm); {trad(\"log\"),trad(\"cos\")}", //
        "{HoldComplete(1/Log(u)),HoldComplete(ArcCos(u))}");
  }

  @Test
  public void testTraditionalText() {
    check("ToExpression(\"u(*note*)+cos(* a (*b*) *)(v)\",TraditionalForm,Hold)", //
        "Hold(u+Cos(v))");
    check("ToExpression(\"g''(u)\",TraditionalForm,Hold)===Hold(Derivative(2)[g][u])", //
        "True");
    check("ToExpression(\"g(u)(v)\",TraditionalForm,Hold)===Hold(g(u)[v])", //
        "True");
    // no call: a sum in front of the parentheses, or a space between them
    check("{ToExpression(\"(u+v)(w)\",TraditionalForm,Hold),"
        + "ToExpression(\"g(u) (v)\",TraditionalForm,Hold)}", //
        "{Hold((u+v)*w),Hold(g(u)*v)}");
  }

  @Test
  public void testFormatDefinitionInParentheses() {
    check("Format(shown(u_)):=u; ToBoxes(7-shown(p+q))[[1,3,1]]", //
        "RowBox({(,RowBox({p,+,q}),)})");
    check("Format(shown(u_)):=u; ToBoxes(shown(p||q)&&r)[[1,1,1]]", //
        "RowBox({(,RowBox({p,||,q}),)})");
    check("Format(shown(u_)):=u; ToBoxes(7-shown(p))[[1,3,1]]", //
        "p");
  }
}
