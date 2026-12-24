package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Patterns which are the value of a computation. */
public class ComputedPatternTest extends ExprEvaluatorTestCase {

  @Test
  public void testMatchComputedPattern() {
    check("MatchQ(h(h(3)),Nest(h,_,2))", //
        "True");
    check("FreeQ({1,h(h(3))},Nest(h,_,2))", //
        "False");
    check("Position({1,h(h(3)),h(2)},Nest(h,_,2))", //
        "{{2}}");
    check("DeleteCases({1,h(h(3)),h(2)},Nest(h,_,2))", //
        "{1,h(2)}");
    check("FirstCase({1,h(h(3)),h(2)},Nest(h,_,2))", //
        "h(h(3))");
    check("MatchQ(h(3),Identity(h(_)))", //
        "True");
  }

  @Test
  public void testConditionOfRuleInDefinition() {
    check("objs={hp,he}; " //
            + "ruleInDefinition(e_):=e/.(h:(Alternatives@@objs))[a__]/;h=!=he:>h[a,1]; " //
            + "{ruleInDefinition(hp(2)),ruleInDefinition(he(2)),ruleInDefinition(hq(2))}", //
        "{hp(2,1),he(2),hq(2)}");
  }

  @Test
  public void testRepeatedBlanks() {
    check("MatchQ(u==v,_==_)", //
        "False");
    check("MatchQ(u!=v,_!=_)", //
        "False");
    check("MatchQ(Mod(u,v),Mod(_,_))", //
        "True");
    check("MatchQ(Xor(u,v),Xor(_,_))", //
        "False");
    check("MatchQ(12,Max(_,_))", //
        "True");
    check("{_==_, Mod(_,_), Min(_,_), Mod(v,v)}", //
        "{True,Mod(_,_),_,0}");
    check("MatchQ({5,6},Nest({#,#}&,_,1))", //
        "True");
    check("MatchQ({5,x},Nest({#,#}&,_Integer,1))", //
        "False");
  }

  @Test
  public void testPatternWithoutMessage() {
    check("Check(MatchQ(Quantity(7,\"Seconds\"),Quantity(_,_)),\"failed\")", //
        "True");
    check("Check(MatchQ(Dt(v,u),Dt(_,_)),\"failed\")", //
        "True");
  }

  /** The blanks of named patterns stay in their patterns. */
  @Test
  public void testNamedPatternsStayAsTheyAre() {
    check("MatchQ(<|u->2,v->3|>, <|a_->b_,c_->d_|>)", //
        "True");
    check("Cases({Mod(u,v),Mod(w,5)}, Mod(a_,b_):>{b,a})", //
        "{{v,u},{5,w}}");
    check("Replace(u==v, (a_==b_):>{b,a})", //
        "{v,u}");
  }

  /** Inside of an orderless function a blank covers any argument, a compound pattern only itself. */
  @Test
  public void testRuleOrderInOrderlessFunctions() {
    check("ClearAll(r); r(u_*v_):=1; r(u_*(c_+d_)):=2; r(k*(m+n))", //
        "2");
    check("ClearAll(r); r(u_+v_):=1; r(u_+v_^3):=2; r(k+m^3)", //
        "2");
    check("ClearAll(r); r(u_*v_):=1; r(5*v_):=2; r(5*k)", //
        "2");
    check("ClearAll(r); r(u_*v_):=1; r(u_*Cos(c_)):=2; r(k*Cos(m))", //
        "2");
    check("ClearAll(r); r(u_^v_):=1; r((c_+d_)^v_):=2; r((k+m)^n)", //
        "2");
    check("ClearAll(r); r(u_/v_):=1; r(u_/(c_+d_)):=2; r(k/(m+n))", //
        "1");
    check("ClearAll(r); r(u_/v_,z_Symbol):=1; r(u_/(c_+d_*z_),z_Symbol):=2; r(k/(m+n*z),z)", //
        "1");
    check("ClearAll(r); r(u_*v_^3):=1; r(u_*(c_+d_)^3):=2; r(k*(m+n)^3)", //
        "1");
    check("ClearAll(r,q); SetAttributes(q,{Flat,Orderless}); r(q(u_,v_)):=1; r(q(u_,w(v_))):=2; r(q(k,w(m)))", //
        "2");
  }
}
