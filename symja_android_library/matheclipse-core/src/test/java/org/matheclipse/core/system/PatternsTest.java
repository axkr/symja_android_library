package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.matheclipse.core.expression.F.CN1D2;
import static org.matheclipse.core.expression.F.Integrate;
import static org.matheclipse.core.expression.F.Plus;
import static org.matheclipse.core.expression.F.Power;
import static org.matheclipse.core.expression.F.Sqr;
import static org.matheclipse.core.expression.F.Times;
import static org.matheclipse.core.expression.F.a_;
import static org.matheclipse.core.expression.F.ast;
import static org.matheclipse.core.expression.F.b_DEFAULT;
import static org.matheclipse.core.expression.F.c_;
import static org.matheclipse.core.expression.F.d_DEFAULT;
import static org.matheclipse.core.expression.F.x_;
import static org.matheclipse.core.expression.F.x_Symbol;
import static org.matheclipse.core.expression.S.a;
import static org.matheclipse.core.expression.S.f;
import static org.matheclipse.core.expression.S.x;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.patternmatching.PatternMatcher;
import org.matheclipse.core.patternmatching.RulesData;

public class PatternsTest extends ExprEvaluatorTestCase {

  @Test
  public void testRepeatedDefinitionsPrecedeSequenceFallback() {
    check("f(__) := fallback; f(x_, r : Repeated(_Integer)) := specific; "
        + "{f(a,1), f(a,1,2), f(a,b)}", "{specific,specific,fallback}");
    check("Clear(f); f(x_, r : Repeated(_Integer)) := specific; f(__) := fallback; "
        + "{f(a,1), f(a,1,2), f(a,b)}", "{specific,specific,fallback}");
    check("Clear(f); f(__) := fallback; "
        + "f(x_, {s_Symbol, lo_?NumericQ, hi_?NumericQ}, "
        + "r : Repeated({_Symbol | {_Symbol, _?NumericQ | Automatic}, ___?NumericQ}), "
        + "OptionsPattern()) := specific; f(x,{x,-1,1},{{n,4},1,7,1})", "specific");
    check("Clear(f); f(___) := fallback; f(RepeatedNull(_Integer)) := specific; "
        + "{f(),f(1,2),f(a)}", "{specific,specific,fallback}");
    check("Clear(f); f(__) := fallback; f(Repeated(_Integer,{2,3})) := specific; "
        + "{f(1),f(1,2),f(1,2,3),f(1,2,3,4)}", "{fallback,specific,specific,fallback}");
    check("Clear(f); f(__Integer) := 1; f(Repeated(_Real)) := 2; "
        + "{f(1,2),f(1.0,2.0)}", "{1,2}");
    check("Clear(f)", "");
  }

  @Override
  public void check(String evalString, String expectedResult) {
    check(evaluator, evalString, expectedResult, "", -1);
  }

  /**
   * A pattern head that leaves its pattern alone answers <code>NIL</code>, which is the other way
   * of saying that nothing changed. <code>HoldPattern</code> only compared the result by identity,
   * so for an <code>Optional</code> argument it wrapped the sentinel and produced
   * <code>HoldPattern(NIL)</code> - a <code>NIL</code> leaking into a result, which nothing may
   * ever do. Mathematica answers <code>HoldPattern[x_:1]</code> here.
   */
  @Test
  public void testHoldPatternOptional() {
    check("HoldPattern(x_:1)", "HoldPattern(x_:1)");
    check("HoldPattern(Optional(x_,1))", "HoldPattern(x_:1)");
    check("FullForm(HoldPattern(x_:1))", "HoldPattern(Optional(Pattern(x, Blank()), 1))");
    // the pattern heads that already worked have to keep working
    check("HoldPattern(x_)", "HoldPattern(x_)");
    check("HoldPattern(x__)", "HoldPattern(x__)");
    check("HoldPattern(x_Integer)", "HoldPattern(x_Integer)");
    check("HoldPattern(f(x_))", "HoldPattern(f(x_))");
    // and it still matches what it is for
    check("MatchQ(1, HoldPattern(x_:1))", "True");
  }

  @Test
  public void testPriority001() {

    IASTAppendable ast1 = ast(f);
    ast1.append(a_);
    IASTAppendable ast2 = ast(f);
    ast2.append(Times(a_, x_));
    PatternMatcher pm1 = new PatternMatcher(ast1);
    PatternMatcher pm2 = new PatternMatcher(ast2);
    int cpr = pm1.equivalentTo(pm2);
    assertEquals(cpr, 1);
  }

  @Test
  public void testPriority002() {

    IASTAppendable ast1 = ast(f);
    ast1.append(Times(a, x));
    IASTAppendable ast2 = ast(f);
    ast2.append(Times(a_, x_));
    PatternMatcher pm1 = new PatternMatcher(ast1);
    PatternMatcher pm2 = new PatternMatcher(ast2);
    int cpr = pm1.equivalentTo(pm2);
    assertEquals(cpr, -1);
  }

  @Test
  public void testComplicatedPatternRule001() {
    IExpr expr = F.Integrate(F.unaryAST1(F.unaryAST1(F.Derivative(F.n_), F.f_), F.x_), F.x_Symbol);
    assertEquals("Integrate(Derivative(n_)[f_][x_],x_Symbol)", //
        expr.toString());
    boolean isComplicated = RulesData.isComplicatedPatternRule(expr);
    assertTrue(isComplicated);
  }

  @Test
  public void testComplicatedPatternRule002() {
    IExpr expr = F.Integrate(F.Times(F.x_, F.Power(F.y_, F.z_DEFAULT)), F.x_Symbol);
    assertEquals("Integrate(x_*y_^z_.,x_Symbol)", //
        expr.toString());
    boolean isComplicated = RulesData.isComplicatedPatternRule(expr);
    assertFalse(isComplicated);
  }

  @Test
  public void testPatternHashCode() {
    IAST expr1 = Integrate(Times(Power(Plus(a_, Times(b_DEFAULT, Sqr(x_))), CN1D2),
        Power(Plus(c_, Times(d_DEFAULT, Sqr(x_))), CN1D2)), x_Symbol);
    // System.out.println("expr.patternHashCode 1: " + expr1.patternHashCode());
    IAST expr2 =
        F.Integrate(F.Times(F.Sqrt(F.Subtract(F.C2, F.Sqr(x))), F.Sqrt(F.Plus(F.C1, F.Sqr(x)))), x);
    // System.out.println("expr.patternHashCode 2: " + expr2.patternHashCode());
    assertEquals(expr1.patternHashCode(), expr2.patternHashCode());
  }

  @Test
  public void testEvaluatedPatternRule() {
    check("f(a_+b_,a_,b_) := {a,b}", //
        "");
    check("Definition(f)", //
        "f((a_) + (b_),a_,b_):={a,b}");
    check("f(5,3,2)", //
        "f(5,3,2)");

    check("g(a_,b_,a_+b_) := {a,b}", //
        "");
    check("g(3,2,5)", //
        "g(3,2,5)");
  }

  @Test
  public void testDocOptions() {
    // TODO doc/Options
    check("Options(f) = {n -> 2}", //
        "{n->2}");
    check("Options(f)", //
        "{n->2}");
    check("f(x_, OptionsPattern(f)) := x ^ OptionValue(n)", //
        "");
    check("f(x)", //
        "x^2");
    check("f(x, n -> 3)", //
        "x^3");
  }

  @Test
  public void testMatchQ() {
    check("MatchQ(3 + x, HoldPattern(_ + _))", //
        "True");
    check("MatchQ(3 + x,  _ + _ )", //
        "False");
    check("MatchQ(a* I*3, (f1_.)* Complex(0, 3))", //
        "True");
    check("MatchQ(a* I*3, (f1_.)* Complex(0, j_))", //
        "True");
    check("MatchQ(a*(1+I*3), (f1_.)* Complex(0, j_))", //
        "False");

    // x has to match a_.*y_^n_. with both default values filled (a->1, n->1). Sharing the pattern
    // name y with another argument binds it first, so the sub-pattern is rebuilt as x^n_. - its
    // pattern flags still have to be seen, or the default value of the exponent is never tried.
    check("MatchQ({x, x}, {a_.*y_^n_., y_})", //
        "True");
    check("MatchQ({x, x}, {a_.*y_^n_., z_})", //
        "True");
    check("ReplaceAll({x, x}, {a_.*y_^n_., y_} :> {a, y, n})", //
        "{1,x,1}");
    check("ReplaceAll({2*x^3, x}, {a_.*y_^n_., y_} :> {a, y, n})", //
        "{2,x,3}");
    // this is Rubi's MonomialExponent[a_.*x_^n_., x_Symbol] applied to a bare x
    check("mexp(a_.*y_^n_., y_Symbol) := n; mexp(x, x)", //
        "1");
  }

  @Test
  public void testOptions() {
    // TODO define options for Plot and other built-ins
    // check("Options(Plot)", //
    // "");
    check("Options(Options)", //
        "{}");
    check("Options(Union)", //
        "{SameTest->Automatic}");
    check("Options(f) = {a -> 1, b -> 2};", //
        "");
    check("Options(f)", //
        "{a->1,b->2}");
    check("f(x_, OptionsPattern()) := {x, OptionValue(a)}", //
        "");
    check("f(7, a -> uuu)", //
        "{7,uuu}");
    check("Options(Plus)", //
        "{}");
    check("Options(Factor)", //
        "{Extension->None,GaussianIntegers->False,Modulus->0,Trig->False}");
    // a list of names gives the rules in the order of the names
    check("Options(h) = {u -> 4, v :> w, z -> 0}; Options(h, {z, u, k})", //
        "{z->0,u->4}");
    check("Options(Factor, {Modulus, Extension})", //
        "{Modulus->0,Extension->None}");
    // a repeated name repeats its rules
    check("Options(h) = {u -> 4, v :> w, z -> 0}; Options(h, {v, z, v})", //
        "{v:>w,z->0,v:>w}");
  }

  @Test
  public void testBlockAndIteratorInsideCondition() {
    // a Block and an iterator which run inside a condition
    check("blkpos(x_) := Block({w = x}, w > 0); blkt(y_) := y /; blkpos(y); {blkt(2), blkt(-1)}", //
        "{2,blkt(-1)}");
    check("tblt(x_) := x /; Total(Table(k, {k, x})) > 3; {tblt(1), tblt(3), tblt(1)}", //
        "{tblt(1),3,tblt(1)}");
    // a condition which reads a variable that a Block changes later
    check("glbv = 1; glbt(x_) := x /; glbv == 2; {glbt(5), Block({glbv = 2}, glbt(5)), glbt(5)}", //
        "{glbt(5),5,glbt(5)}");
    // a condition which reads the local value of a Block
    check("lclv = 0; lclt(x_) := x /; lclv > 0; " //
        + "{Block({lclv = 1}, lclt(7)), lclt(7), Block({lclv = 1}, lclt(7))}", //
        "{7,lclt(7),7}");
    // a stored value, then a Block evaluated inside a condition
    check("strd = lclt(8); prnt(x_, n_) := Block({lvl = n}, lvl >= 0); " //
        + "cndp(y_) := y /; prnt(y, 1); {cndp(3), strd}", //
        "{3,lclt(8)}");
    check("lclv = 1; strd", //
        "8");
  }

  @Test
  public void testFreeQMemberQManyAlternatives() {
    // symbols and strings among many alternatives, with other patterns after them
    check("alts = Alternatives(p1, p2, p3, p4, \"s\", q(_Integer), 2.5); " //
        + "{FreeQ(f(g(a), h(b)), alts), FreeQ(f(g(a), p3), alts), FreeQ(f(\"s\"), alts), " //
        + "FreeQ(f(q(7)), alts), FreeQ(f(q(x)), alts), FreeQ(f(2.5), alts), FreeQ(p4(x), alts)}", //
        "{True,False,False,False,True,False,False}");
    check("{FreeQ(p4(x), alts, Heads -> False), FreeQ(f(p2), alts, {2}), FreeQ(f(g(p2)), alts, {2})}", //
        "{True,True,False}");
    check("{MemberQ({a, \"s\", c}, alts), MemberQ({a, q(2)}, alts), MemberQ({a, q(b)}, alts), " //
        + "MemberQ({{p1}}, alts)}", //
        "{True,True,False,False}");
    // only symbols
    check("FreeQ({x, y + z}, Alternatives(u1, u2, u3, u4, z))", //
        "False");
  }

  @Test
  public void testOptionsDelayedFromOtherSymbol() {
    // the delayed right-hand side is evaluated when the options are read
    check("Options(optsrc) = {Method -> fast, Tolerance -> 3}; " //
        + "Options(optdst) := Options(optsrc); Options(optdst)", //
        "{Method->fast,Tolerance->3}");
    check("Length(Options(optdst))", //
        "2");
    check("Options(optsrc) = {Tolerance -> 5}; Options(optdst)", //
        "{Tolerance->5}");
    check("optdstf(x_, OptionsPattern(optdst)) := {x, OptionValue(Tolerance)}; optdstf(1)", //
        "{1,5}");
  }

  @Test
  public void testOptionsOfAnExpressionByHead() {
    // a function with options of its own: the rules and lists of rules at the end
    check("Options(Graphics({Disk()}, {Axes -> True, ImageSize :> 100}))", //
        "{Axes->True,ImageSize:>100}");
    check("Options(Graphics3D({Sphere()}, {Boxed -> False}, Axes -> False), Boxed)", //
        "{Boxed->False}");
    check("Options(Grid({{x, y}}, Spacings -> 2, {Frame -> True}))", //
        "{Spacings->2,Frame->True}");
    check("AbsoluteOptions(Grid({{x}}, Background -> Red, Spacings -> 3), Spacings)", //
        "{Spacings->3}");
    // the run ends at the first argument which is no option
    check("Options(Grid({{x}}, Frame -> True, y))", //
        "{}");
    // a head without options: the last argument, a rule or a list of rules, if no other argument
    // is one
    check("{Options(h(u, {p -> 1, q :> 2})), Options(h(p -> 1)), Options(h(u, v, w -> 3))}", //
        "{{p->1,q:>2},{p->1},{w->3}}");
    check("{Options(h(u, {p -> 1}, w -> 3)), Options(h(u, p -> 1, q -> 2)), Options(h(p -> 1, u))}", //
        "{{},{},{}}");
  }

  @Test
  public void testOptional() {
    check("ReplaceList({a,b,c},{a_:5,b__}->{{a},{b}})", //
        "{{{a},{b,c}},{{5},{a,b,c}}}");

    check("g(b_.?IntegerQ) :={b}", //
        "");

    check("f(a)/.f(a,b_.)->{a,b}", //
        "f(a)");
    check("f(a,b)/.f(a,b_.)->{a,b}", //
        "{a,b}");
    check("f(a)/.f(a,b_:c)->{a,b}", //
        "{a,c}");
    check("f(a,b)/.f(a,b_:c)->{a,b}", //
        "{a,b}");

    check("f(x,y)/.f(a__,b_.)->{{a},{b}}", //
        "{{x},{y}}");
    check("f(x,y)/.f(a___,b_.)->{{a},{b}}", //
        "{{x},{y}}");
    check("f(x,y)/.f(a__,b_:c)->{{a},{b}}", //
        "{{x},{y}}");
    check("f(x,y)/.f(a___,b_:c)->{{a},{b}}", //
        "{{x},{y}}");

    check("f(x,y)/.f(a___,b_:c,d_:e)->{{a},{b},{d}}", //
        "{{},{x},{y}}");
    check("f(x)/.f(a_,b_:y,c_:z)->{{a},{b},{c}}", //
        "{{x},{y},{z}}");
    check("f( )/.f(a_,b_:y,c_:z)->{{a},{b},{c}}", //
        "f()");
    check("f(x,i,j)/.f(a_,b_:y,c_:z)->{{a},{b},{c}}", //
        "{{x},{i},{j}}");
    check("a /.f(a,c_.)->{{c}}", //
        "a");

    check("a /. a + c_.->{{c}}", //
        "{{0}}");

    check("MatchQ(a,f(a,c_.))", //
        "False");
    check("MatchQ(a,a+c_.)", //
        "True");

    check("a/.a+c_.+d_.->{{c},{d}}", //
        "{{0},{0}}");
    check("Cos(x)/.(_+c_.+d_.)->{{c},{d}}", //
        "{{0},{0}}");

    check("5*a/.Optional(c1_?NumberQ)*a_->{{c1},{a}}", //
        "{{5},{a}}");
    check("a/.Optional(c1_?NumberQ)*a_->{{c1},{a}}", //
        "{{1},{a}}");

    check("MatchQ(f(a,b),f(c1__?NumberQ))", //
        "False");
    check("MatchQ(f(1,2),f(c1__?NumberQ))", //
        "True");
    check("MatchQ(f(1,2),f(Optional(c1__?NumberQ)))", //
        "False");
    check("MatchQ(f(1),f(Optional(c1__?NumberQ)))", //
        "True");

    check("ReplaceList({a,b,c},{a_:5,b__}->{{a},{b}})", //
        "{{{a},{b,c}},{{5},{a,b,c}}}");
    // TODO add missing combinations
    check("ReplaceList({a,b,c},{a_:5,b_:6,c___}->{{a},{b},{c}})", //
        "{{{a},{b},{c}},{{5},{6},{a,b,c}}}");

    check("MatchQ(-x,p_.)", //
        "True");
    check("MatchQ(-x*a,p_.*a)", //
        "True");
    check("MatchQ(__, Optional(1)*a_)", //
        "True");
    check("MatchQ(x^x, x^Optional(exp_))", //
        "True");

    check("f(a) /. f(x_, y_:3) -> {x, y}", "{a,3}");

    check("f(x_, Optional(y_,1)) := {x, y}", "");
    check("f(1, 2)", "{1,2}");
    check("f(a)", "{a,1}");

    check("g(x_, y_:1) := {x, y}", "");
    check("g(1, 2)", "{1,2}");
    check("g(a)", "{a,1}");

    // check("Default(h)=0", "0");
    // check("h(a) /. h(x_, y_.) -> {x, y}", "");

  }

  @Test
  public void testDocOptionValue() {
    // TODO doc/OptionValue
    check("f(a->3) /. f(OptionsPattern({})) -> {OptionValue(a)}", //
        "{3}");
    check("f(a->3) /. f(OptionsPattern({})) -> {OptionValue(b)}", //
        "{b}");
    check("f(a->3) /. f(OptionsPattern({})) -> {OptionValue(a+b)}", //
        "{a+b}");
    check("f(a->5) /. f(OptionsPattern({})) -> {OptionValue(Symbol(\"a\"))}", //
        "{5}");
  }

  @Test
  public void testOptionValueEvaluatesTheName() {
    // an alias s2 = s1 names the option s1, also in the condition of a definition
    check("optAlias = optName; OptionValue({optName -> 5}, optAlias)", //
        "5");
    check("ov1(z_, opts : OptionsPattern()) := {z} /; !OptionValue({opts}, optAlias); "
        + "{ov1(1, optName -> False), ov1(1, optName -> True)}", //
        "{{1},ov1(1,optname->True)}");
  }

  @Test
  public void testTestedSequenceBeforeOtherArguments() {
    // x__?test in front of other arguments takes as many elements as pass the test
    check("pq7(3, 4, {u}, {v}) /. pq7(n__?IntegerQ, s_List, t_List) :> {{n}, s, t}", //
        "{{3,4},{u},{v}}");
    check("pq7(3, w, {u}, {v}) /. pq7(n__?IntegerQ, s_List, t_List) :> {{n}, s, t}", //
        "pq7(3,w,{u},{v})");
    check("pq7(1, 2, z, 5) /. pq7(n__?IntegerQ, s_Symbol, r___) :> {{n}, s, {r}}", //
        "{{1,2},z,{5}}");
  }

  @Test
  public void testUnnamedTestedSequenceBeforeOtherArguments() {
    check("MatchQ({x,0,1}, {_Symbol,___?NumericQ,___Rule})", "True");
    check("MatchQ({x}, {_Symbol,___?NumericQ,___Rule})", "True");
    check("MatchQ({x,a->1}, {_Symbol,___?NumericQ,___Rule})", "True");
    check("MatchQ({x,0,1,a->2}, {_Symbol,___?NumericQ,___Rule})", "True");
    check("MatchQ({x,0,y}, {_Symbol,___?NumericQ,___Rule})", "False");
    check("MatchQ({x}, {_Symbol,__?NumericQ,___Rule})", "False");
    check("MatchQ({x,0,1}, {_Symbol,__?NumericQ,___Rule})", "True");
    check("{1,2,3} /. {___?IntegerQ, last_Integer} :> last", "3");
    check("{1,2,3} /. {___?IntegerQ, rest__} :> {rest}", "{1,2,3}");
    check("{1,2,a,b} /. {__?IntegerQ,rest__?SymbolQ} :> {rest}", "{a,b}");
    check("MatchQ({1,2,a,b}, {__?IntegerQ,__?SymbolQ})", "True");
    check("MatchQ({1,2,a,3}, {__?IntegerQ,__?SymbolQ})", "False");
    check("MatchQ({1,2,a}, {__Integer?Positive,_Symbol})", "True");
    check("MatchQ({1,-2,a}, {__Integer?Positive,_Symbol})", "False");
    check("seqControls(body_, params:({_Symbol,___?NumericQ,___Rule}).., OptionsPattern())"
        + ":=Hold(body,params); seqControls(x,{x,0,1},{y,0,2,a->3})", //
        "Hold(x,{x,0,1},{y,0,2,a->3})");
  }

  @Test
  public void testSequenceInAPatternIsSpliced() {
    // the pattern of MatchQ is evaluated: a Sequence in it is spliced
    check("seqOrd = {u^2, v^2}; MatchQ({s, u^2, v^2, w}, {___, Sequence @@ seqOrd, ___})", //
        "True");
    check("MatchQ({s, u, v}, {___, Sequence(u, v)})", //
        "True");
  }

  @Test
  public void testOptionValueWithAConditionOnTheLeftHandSide() {
    // OptionValue(name) reads the options of the head of lhs /; test
    check("Options(ovc) = {ovo -> True}; "
        + "ovc(z_List, OptionsPattern()) /; Length(z) > 0 := ovr(z) /; OptionValue(ovo); "
        + "{ovc({1}), ovc({1}, ovo -> False), ovc({})}", //
        "{ovr({1}),ovc({1},ovo->False),ovc({})}");
  }

  @Test
  public void testPatternHeadTakesOneOperand() {
    // g_[y__] in a Flat head takes exactly one operand, never a group wrapped in the head
    check("SetAttributes(flo2, {Flat, Orderless}); "
        + "ReplaceList(flo2(u(1), v(2), w(3)), flo2(g_[y__], w(3)) :> g)", //
        "{}");
    check("ReplaceList(flo2(u(1), w(3)), flo2(g_[y__], w(3)) :> {g, y})", //
        "{{u,1}}");
    check("ReplaceList(u(1)*v(2)*w(3), g_[y__]*w(3) :> g)", //
        "{}");
    // a named pattern still takes a group
    check("ReplaceList(flo2(u(1), v(2), w(3)), flo2(x_, w(3)) :> x)", //
        "{flo2(u(1),v(2))}");
  }

  @Test
  public void testSequenceOfTheRightHandSideStaysOneArgument() {
    // a Sequence written in the right-hand side keeps its place when a pattern inside it is
    // replaced
    check("seqRhs(x_) := Hold(Unevaluated(Sequence(\"+\", x))); FullForm(seqRhs(7))", //
        "Hold(Unevaluated(Sequence(\"+\", 7)))");
    check("seqRhs2(x_) := If(True, Unevaluated(Sequence(\"+\", x + x))); {0, seqRhs2(k), 1}", //
        "{0,+,2*k,1}");
  }

  @Test
  public void testOptionValue() {

    check("gg(x_, OptionsPattern({n->2})) := x ^ OptionValue(n)", //
        "");
    check("gg(x, n->4)", //
        "x^4");
    check("gg(x, {{{n->4}}})", //
        "x^4");
    // TODO
    check("OptionValue({foo`a -> 1}, bar`a)", //
        "1");

    check("Options(tt) = {\"aa\" -> a1, \"bb\" -> b1}", //
        "{aa->a1,bb->b1}");
    check("tt(x_, opts : OptionsPattern()) := {x, opts}", //
        "");
    check("tt(test, \"aa\"->r1)", //
        "{test,aa->r1}");
    check("tt(test,  aa ->r1)", //
        "{test,aa->r1}");
    check("tt(test, \"aa\"->r1, \"a2\"->r2 )", //
        "{test,aa->r1,a2->r2}");
    check("ClearAll(tt)", //
        "");
    check("Options(tt) = {\"aa\" -> a1, \"bb\" -> b1}", //
        "{aa->a1,bb->b1}");
    check("tt(x_,  OptionsPattern()) := {x, OptionValue(aa)}", //
        "");
    check("tt(test,  \"aa\" ->r1)", //
        "{test,r1}");
    check("tt(test,  aa ->r1)", //
        "{test,r1}");
    check("tt(test)", //
        "{test,a1}");

    check(
        "Options(f) = {a -> 1}; " + "Options(g) = {a -> 2};"
            + "f(g(OptionsPattern()), OptionsPattern()) := "
            + "{OptionValue(a), OptionValue(f,a), OptionValue(g,a)}", //
        "");

    check("f(g(a->10),a->11)", //
        "{11,11,10}");
    check("f(g( ),a->11)", //
        "{11,11,2}");
    check("f(g())", //
        "{1,1,2}");

    check("Options(f) = {a -> a0, b -> b0}", //
        "{a->a0,b->b0}");
    check("f(x_, OptionsPattern()) := {x, OptionValue(a)}", //
        "");
    check("f(7, a -> test)", //
        "{7,test}");
    check("f(7)", //
        "{7,a0}");

    check("Options(f) = {a -> x, b -> y}", //
        "{a->x,b->y}");
    check("OptionValue(f, {b -> 5}, {a, b})", //
        "{x,5}");
    check("{a, b} /. {b -> 5} /. Options(f)", //
        "{x,5}");
    check("OptionValue(f, {a -> 7, b -> a}, {a, b})", //
        "{7,a}");
    check("{a, b} /. {a -> 7, b -> a} /. Options(f)", //
        "{7,x}");

    check("OptionValue({a -> 1}, {a, b})", //
        "{1,b}");
    check("OptionValue({opt -> 1}, opt)", //
        "1");
    check("OptionValue({\"opt\" -> 1}, \"opt\")", //
        "1");
    check("OptionValue({opt -> 1}, \"opt\")", //
        "1");
    check("OptionValue({\"opt\" -> 1}, opt)", //
        "1");

    check("ClearAll(f,g)", //
        "");
    check(
        "Options(f) = {a -> 1}; " + "Options(g) = {a -> 2};" + "f(g(OptionsPattern())) := "
            + "{OptionValue(a), OptionValue(f,a), OptionValue(g,a)}", //
        "");
    check("f(g())", //
        "{OptionValue(a),1,2}");

    check("Options(f3):={a->12}", //
        "");
    check("f3(x_,OptionsPattern()):=x^OptionValue(a)", //
        "");
    check("f3(y)", //
        "y^12");

    check("Options(f4):={a->12}", //
        "");
    check("f4(x_,OptionsPattern({a:>4})):=x^OptionValue(a)", //
        "");
    check("f4(y)", //
        "y^4");
  }

  @Test
  public void testOptionsPattern() {
    check("Options(f)={a->a0, b->b0};", //
        "");
    check("f(x_,OptionsPattern()):={x, OptionValue(a)}", //
        "");
    check("f(11, a->iam)", //
        "{11,iam}");
    check("f(22)", //
        "{22,a0}");
    check("f(x_,OptionsPattern({a -> a0, b -> b0})):={x, OptionValue(a)}", //
        "");
    check("f(11)", //
        "{11,a0}");
    check("opts:OptionsPattern() // FullForm", //
        "Pattern(opts,OptionsPattern())");
    check("OptionsPattern() // FullForm", //
        "OptionsPattern()");
  }


  @Test
  public void testReplace() {
    check(
        "Replace({1,3,2},{{1,2,3}->1,{1,3,2}->2,{2,1,3}->3,{2,3,1}->4,{3,1,2}->5,{3,2,1}->6,_->0})", //
        "2");

    // an association can be used like its list of rules
    check("Replace(\"a\", <|\"a\" -> 1, \"b\" -> 2|>)", //
        "1");
    check("Replace(\"c\", <|\"a\" -> 1, \"b\" -> 2|>)", //
        "c");
    check("Replace(\"a\", <|\"a\" -> 1|>, {0})", //
        "1");
    check("Replace(x, <||>)", //
        "x");
    check("Replace(a, <|a :> 1|>)", //
        "1");
    // the keys of an association are looked up literally - a key which contains a pattern is not
    // matched as a pattern, although the same rule in a list is
    check("Replace(f(a), <|f(x_) -> x^2|>)", //
        "f(a)");
    check("Replace(f(a), {f(x_) -> x^2})", //
        "a^2");
    check("Replace(a + b, <|x_ + y_ :> {x, y}|>)", //
        "a+b");
    // a list of associations threads like a list of lists of rules
    check("Replace(a, {<|a -> 1|>, <|a -> 2|>})", //
        "{1,2}");
    check("Replace(a, {{a -> 1}, <|a -> 2|>})", //
        "{1,2}");
    check("Replace(a, {a -> 1, a -> 2})", //
        "1");
    // a dispatch table is accepted in the 2-argument form too
    check("Replace(1, Dispatch({1 -> a, 3 -> b}))", //
        "a");
    check("Replace({1, 2}, Dispatch({1 -> a, 3 -> b}))", //
        "{1,2}");
    // Replace: (42) is neither a list of replacement rules nor a valid dispatch table and cannot
    // be used for replacing.
    check("Replace(\"a\", 42)", //
        "Replace(a,42)");

    check("Replace(<| key -> <|a -> 1, b -> 2|>|>, <|k_ -> v_, y___|> -> {k, v,  y}, {1})", //
        "<|Key->{a,1,b->2}|>");
    check("f( <|key_ -> val_|> ) := <|val -> key|>", //
        "");
    check("f( <|a -> 1|> )", //
        "<|1->a|>");
    check("Replace(<|a -> 1|>, <|key_ -> val_|> :> <|val -> key|>)", //
        "<|1->a|>");
    check("Replace({1, 2}, Dispatch[{1 -> a, 3 -> b}], 1)", //
        "{a,2}");
    check("Replace({a, b}, <|a -> 1, c -> 2|>, 1)", //
        "{1,b}");
    check("Replace(f(f(f(f(x)))), f(x_) :> g(x), All)", //
        "g(g(g(g(x))))");
    check("Replace(f(f(f(f(x)))), f(x_) :> g(x),{0,2})", //
        "g(g(g(f(x))))");

    check("Replace({1, 3, 2, x, 6, Pi}, _?PrimeQ -> \"prim\", {1})", //
        "{1,prim,prim,x,6,Pi}");
    check("Replace({1, 3, 2, x, 6, Pi}, t_ /; Mod[t, 3] == 0 -> \"3*n\", {1})", //
        "{1,3*n,2,x,3*n,Pi}");

    check("Replace(Hold(x + x), x -> 7, {-1})", //
        "Hold(7+7)");
    check("Replace(Hold(7+7), x_ -> x+x, {-1})", //
        "Hold(2*7+2*7)");
    check("Replace(Hold(7+7), x_ :> x+x, {-1})", //
        "Hold((7+7)+(7+7))");
    check("Replace(x,x -> 1)", //
        "1");
    check("Replace({x,y},x -> 1)", //
        "{x,y}");
    check("Replace({x,y},{_,_} -> 1)", //
        "1");
    check("Replace({x,y,z},x -> 1,1)", //
        "{1,y,z}");
    check("Replace({{x},x,{{x}}},x -> 1,2)", //
        "{{1},1,{{x}}}");
    check("Replace({x,{x}},x -> 1,{2})", //
        "{x,{1}}");
    check("Replace({x,x(x)},x -> 1,2)", //
        "{1,x(1)}");

    // By default, only the top level is searched for matches
    check("Replace(1 + x, {x -> 2})", //
        "1+x");
    // use Replace() as an operator
    check("Replace({x_ -> x + 1})[10]", //
        "11");
    // Replace replaces the deepest levels first
    check("Replace(x(1), {x(1) -> y, 1 -> 2}, All)", //
        "x(2)");
    // Replace stops after the first replacement
    check("Replace(x, {x -> {}, _List -> y})", //
        "{}");
    check("Replace(x^2, x^2 -> a + b)", //
        "a+b");
    check("Replace(1+x^2, x^2 -> a + b)", //
        "1+x^2");

    check("Replace(x, {x -> a, x -> b})", //
        "a");
    check("Replace(x, {y -> a, x -> b, x->c})", //
        "b");

    check("Replace(x, {{x -> a}, {x -> b}})", //
        "{a,b}");
    check("Replace(x, {{x -> a}, {d -> b}})", //
        "{a,x}");
    check("Replace(x, {{e->q, x -> a}, {x -> b}})", //
        "{a,b}");

    // Test with level specification
    check("Replace(f(1, x^2,x^2), x^2 -> a + b, {1})", //
        "f(1,a+b,a+b)");
    check("Replace(f(1, x^2,x^2), z -> a + b, {1})", //
        "f(1,x^2,x^2)");
    check("Replace(f(1, x^2,x^2), {{1 -> a + b},{x^2 -> a + b}}, {1})", //
        "{f(a+b,x^2,x^2),f(1,a+b,a+b)}");
    check("Replace(f(1, x^2,x^2), {{z -> a + b},{w -> a + b}}, {1})", //
        "{f(1,x^2,x^2),f(1,x^2,x^2)}");
    check("Replace(f(1, x, x), {y -> a, x -> b, x->c}, {1})", //
        "f(1,b,b)");
    check("Replace(f(1, x, x), {y -> a, z -> b, w->c}, {1})", //
        "f(1,x,x)");
    // check("Replace({x, x, x}, x :> RandomReal(), {1})",
    // "{0.20251412388709988,0.7585256738344558,0.0882472501351631}");
  }

  @Test
  public void testReplaceAll() {
    check("f(x)/.x ->-x", //
        "f(-x)");
    // example from https://en.wikipedia.org/wiki/Wolfram_Language
    // check(
    // "sortRule := {x___,y_,z_,k___} /; y>z -> {x,z,y,k}", //
    // "");
    // check(
    // "{ 9, 5, 3, 1, 2, 4 } /. sortRule", //
    // "{5,9,3,1,2,4}");
    //
    // check(
    // "1/.(2)", //
    // "1/.2");
    // // parse as floating point number
    // check(
    // "1/.2", //
    // "5.0");

    // https://mathematica.stackexchange.com/a/9234/21734
    // print depth-first preorder
    check("{{1, {2, 3}}, {4, 5}} /. _?Print -> Null;", //
        "");

    check("<|a -> b|> /. b :> x", //
        "<|a->x|>");
    check("<|a -> 1|> /. <|a -> x_|> :> x", //
        "1");
    check("{1, 2} /. Dispatch({1 -> a, 3 -> b})", //
        "{a,2}");
    check("{1, 2} /. <|4 -> a, 2 -> b|>", //
        "{1,b}");
    check("\"a\" /. <|\"a\" -> 1, \"b\" -> 2|>", //
        "1");
    check("\"a\" //. <|\"a\" -> 1, \"b\" -> 2|>", //
        "1");
    check("ReplaceRepeated(a, <|a -> b, b -> c|>)", //
        "c");
    check("f(a) /. <|f(x_) -> x^2|>", //
        "f(a)");
    check("a /. {<|a -> 1|>, <|a -> 2|>}", //
        "{1,2}");
    check("a //. {<|a -> 1|>, <|a -> 2|>}", //
        "{1,2}");

    check("{{}, {a, a}, {a, b}, {a, a, a}, {a}} /. {a ..} -> x", //
        "{{},x,{a,b},x,x}");
    check("{{}, {f(a), f(b)}, {f(a)}, {f(a, b)}, {f(a), g(b)}} /. {f(_) ..} -> x", //
        "{{},x,x,{f(a,b)},{f(a),g(b)}}");
    check("{f( ), f(a,a), f(a,b), f(a,a,a)} /.  f(a..) -> x", //
        "{f(),x,f(a,b),x}");

    check("f(a,b,23,4,5,6)/. x_Integer->test", //
        "f(a,b,test,test,test,test)");
    check("Indeterminate/.x->3", //
        "Indeterminate");
    check("{x,y,z}/.x -> 1", //
        "{1,y,z}");
    check("{x(x),y}/.x -> 1", //
        "{1[1],y}");
    check("{{x,y}}/.x:>Sequence[2,3]", //
        "{{2,3,y}}");
    check("{{x,y},y}/.{_,_} -> {1,1}", //
        "{1,1}");

    check("{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z)} /. f_Power :> (f /. x->10)", //
        "{x,Sin(x),100,x*y,x+y,g(y,x),h(x,y,z)}");
    check("{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z)} /. Sin(x_) -> Sin(10)", //
        "{x,Sin(10),x^2,x*y,x+y,g(y,x),h(x,y,z)}");
    check(
        "{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z),Cos(y)} /. HoldPattern(Plus(t__)) :> (Plus(t) /. x->10)", //
        "{x,Sin(x),x^2,x*y,10+y,g(y,x),h(x,y,z),Cos(y)}");
    check("{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z),Cos(y)} /. Plus(t__) :> (Plus(t) /. x->10)", //
        "{10,Sin(10),100,10*y,10+y,g(y,10),h(10,y,z),Cos(y)}");

    check("{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z),Cos(y)} /. Power(t__) :> (Power(t) /. x->10)", //
        "{10,Sin(10),100,10*y,10+y,g(y,10),h(10,y,z),Cos(y)}");
    check(
        "{x,Sin(x),x^2,x*y,x+y,g(y,x),h(x,y,z),Cos(y)} /. HoldPattern(Power(t__)) :> (Power(t) /. x->10)", //
        "{x,Sin(x),100,x*y,x+y,g(y,x),h(x,y,z),Cos(y)}");

    check("{f(x),g(x),f(x,y),Sin(x+y),f(),f(x,y,z),Cos(y)} /. f(t__) :> a*f(t)", //
        "{a*f(x),g(x),a*f(x,y),Sin(x+y),f(),a*f(x,y,z),Cos(y)}");
    check("{f(x),g(x),f(x,y),Sin(x+y),f(),f(x,y,z),Cos(y)} /. x_f :> a*x", //
        "{a*f(x),g(x),a*f(x,y),Sin(x+y),a*f(),a*f(x,y,z),Cos(y)}");
    check("{f(x),g(x),f(x,y),Sin(x+y),f(),f(x,y,z),Cos(y)} /. f(t___) :> a*f(t)", //
        "{a*f(x),g(x),a*f(x,y),Sin(x+y),a*f(),a*f(x,y,z),Cos(y)}");

    // prints
    // {{1,{2,3}},{4,5}}
    // {1,{2,3}}
    // {2,3}
    // {4,5}
    check("{{1, {2, 3}}, {4, 5}} /. {_, _} ? Print -> Null;", //
        "");
    // prints:
    // {{1,{2,3}},{4,5}}
    // List
    // {1,{2,3}}
    // List
    // 1
    // {2,3}
    // List
    // 2
    // 3
    // {4,5}
    // List
    // 4
    // 5
    check("{{1, {2, 3}}, {4, 5}} /. _?Print -> Null;", //
        "");
    check("g(a + b + c + d, b + d) /. g(x_ + y_, x_) -> p(x, y)", //
        "p(b+d,a+c)");

    check("2*x*y /. {x -> a, y -> b}", //
        "2*a*b");
    check("2*x*y /. {2*x -> a, 2*x*y -> b}", //
        "a*y");
    check("2*x*y /. {x -> a, 2*x*y -> b}", //
        "b");
    check("ReplaceAll(x^2+3*x+12, x->10)", //
        "142");
    check("x_Integer /. x->xvar", //
        "xvar_Integer");
    check("x__ /. x->xvar", //
        "xvar__");
    check("x___ /. x->xvar", //
        "xvar___");
    check("a + b + c /. a + c -> p", //
        "b+p");
    // check("g(a + b + c + d, b + d) /. g(x_ + y_, x_) -> p(x, y)", "p(b+d,a+c)");

    // TODO
    // check("ReplaceAll({a, b, c}, {___, x__, ___} -> {x})", "{a}");
    check("{g(1), Hold(g(1))} /. g(n_) -> n + 1", //
        "{2,Hold(1+1)}");

    check("x /. { }", //
        "x");
    check("x /. {{x -> 1}, {y -> 2}}", //
        "{1,x}");
    check("{a, b, c} /. {a -> b, b -> d}", //
        "{b,d,c}");
    check("{a, b, c} /. a -> b /. b -> d", //
        "{d,d,c}");
    check("{g(1), Hold(g(1))} /. g(n_) -> n + 1", //
        "{2,Hold(1+1)}");

    check("u(v(w,x,y) /. { {}, {w->y}})", //
        "u({v(w,x,y),v(y,x,y)})");
    check("u(v(w,x,y) /. { {}, w->y})", //
        "u(v(w,x,y)/.{{},w->y})");
    check("ReplaceAll(x -> a)[{x, x^2, y, z}]", //
        "{a,a^2,y,z}");
    check("x /. {y -> 2, z -> 3}", //
        "x");
    check("x /. {x -> 1, x -> 3, x -> 7}", //
        "1");
    check("x /. {{x -> 1}, {x -> 3}, {x -> 7}}", //
        "{1,3,7}");
    check("a == b /. _Equal -> 2", //
        "2");
    check("If(1 == k, itstrue, itsfalse) /. _If -> 99", //
        "99");

    check("ReplaceAll({a -> 1})[{a, b}]", //
        "{1,b}");
    check("{x, x^2, y, z} /. x -> a", //
        "{a,a^2,y,z}");
    check("{x, x^2, y, z} /. x -> {a, b}", //
        "{{a,b},{a^2,b^2},y,z}");
    check("Sin(x) /. Sin -> Cos", //
        "Cos(x)");
    check("1 + x^2 + x^4 /. x^p_ -> f(p)", //
        "1+f(2)+f(4)");
    check("x /. {x -> 1, x -> 3, x -> 7}", //
        "1");
    check("x /. {{x -> 1}, {x -> 3}, {x -> 7}}", //
        "{1,3,7}");
    check("x /. {{a->z, x -> 1}, {x -> 3}, {x -> 7}}", //
        "{1,3,7}");
    check("{a, b, c} /. List -> f", //
        "f(a,b,c)");
    check("SetAttributes($r, {OneIdentity, Flat});$r(a, b, b, c) /. $r(x_, x_) -> rp(x)", //
        "$r(a,rp(b),c)");

    check("f(a) + f(b) /. f(x_) -> x^2", //
        "a^2+b^2");
    check("(x_ /; x < 0)", //
        "x_/;x<0");
    check("{1 + a, 2 + a, -3 + a} /. (x_ /; x < 0) + a -> p(x)", //
        "{1+a,2+a,p(-3)}");
    check("$fac(x_ /; x > 0) := x!;$fac(6) + $fac(-4)", //
        "720+$fac(-4)");

    check("f(a + b) + f(a + c) /. f(a + x_) + f(c + y_) -> p(x, y)", //
        "p(b,a)");
    // wrong result
    check("f(a + b) + f(a + c) + f(b + d) /. f(a + x_) + f(c + y_) -> p(x, y)", //
        "f(b+d)+p(b,a)");

    check("g(a + b, a) /. g(x_ + y_, x_) -> p(x, y)", //
        "p(a,b)");
    check("g(a + b, b) /. g(x_ + y_, x_) -> p(x, y)", //
        "p(b,a)");
    check("h(a + b, a + b) /. h(x_ + y_, x_ + z_) -> p(x, y, z)", //
        "p(a,b,b)");
    check(
        "SetAttributes($q, Orderless);f($q(a, b), $q(b, c)) /. f($q(x_, y_), $q(x_, z_)) -> p(x, y, z)", //
        "p(b,a,c)");
    check("g(a + b + c) /. g(x_ + y_) -> p(x, y)", //
        "p(a,b+c)");
    check("g(a + b + c + d) /. g(x_ + y_) -> p(x, y)", //
        "p(a,b+c+d)");
    check("g(a + b + c + d, b + d) /. g(x_ + y_, x_) -> p(x, y)", //
        "p(b+d,a+c)");
    check("a + b + c /. a + c -> p", //
        "b+p");
    check("u(a) + u(b) + v(c) + v(d) /. u(x_) + u(y_) -> u(x + y)", //
        "u(a+b)+v(c)+v(d)");
    check("SetAttributes($r, Flat);$r(a, b, a, b) /. $r(x_, x_) -> rp(x)", //
        "rp($r(a,b))");

    // correct because OneIdentity is set:
    check("SetAttributes($r, {OneIdentity, Flat});$r(a, b, b, c) /. $r(x_, x_) -> rp(x)", //
        "$r(a,rp(b),c)");
    check("SetAttributes($r, {OneIdentity, Flat});$r(a, b, b, c) /. $r(b, b) -> rp(b)", //
        "$r(a,rp(b),c)");

    // wrong because OneIdentity is not set:
    check("SetAttributes($r, Flat);$r(a, b, b, c) /. $r(x_, x_) -> rp(x)", //
        "$r(a,rp(b),c)");
    // wrong because OneIdentity is not set:
    check("SetAttributes($r, Flat);$r(a, b, b, c) /. $r(b, b) -> rp(b)", //
        "$r(a,rp(b),c)");
    // check("","");

    check("{c+d+e} /. x_+y_->{x,y}", //
        "{{c,d+e}}");
    check("{a+b,x,c+d+e} /. x_+y_->{x,y}", //
        "{{a,b},x,{c,d+e}}");
  }

  @Test
  public void testReplaceList() {
    check("ReplaceList(a,b->x)", //
        "{}");

    // an association can be used like its list of rules
    check("ReplaceList(\"a\", <|\"a\" -> 1, \"b\" -> 2|>)", //
        "{1}");
    // the keys of an association are looked up literally, so the pattern key never matches
    check("ReplaceList(a+b, <|x_ + y_ :> {x, y}|>)", //
        "{}");
    check("ReplaceList(a+b, {x_ + y_ :> {x, y}})", //
        "{{a,b},{b,a}}");
    check("ReplaceList(a, <||>)", //
        "{}");
    check("ReplaceList(1, Dispatch({1 -> a, 1 -> b}))", //
        "{a,b}");
    // ReplaceList: (42) is neither a list of replacement rules nor a valid dispatch table and
    // cannot be used for replacing.
    check("ReplaceList(\"a\", 42)", //
        "ReplaceList(a,42)");
    // ReplaceList: Non-negative integer or Infinity expected at position 3 in
    // ReplaceList(a+b+c+d+e+f,x_+y_+z_:>{{x},{y},{z}},-1).
    check("ReplaceList(a+b+c+d+e+f,(x_+y_+z_) :> {{x},{y},{z}},-1)", //
        "ReplaceList(a+b+c+d+e+f,x_+y_+z_:>{{x},{y},{z}},-1)");
    check("ReplaceList(a+b+c+d+e+f,(x_+y_+z_) :> {{x},{y},{z}}, 0)", //
        "{}");
    check("ReplaceList(a+b+c+d+e+f,(x_+y_+z_) :> {{x},{y},{z}}, 3)", //
        "{{{a},{b},{c+d+e+f}},"//
            + "{{a},{c},{b+d+e+f}},"//
            + "{{a},{d},{b+c+e+f}}}");

    check("ReplaceList({b*x, a*b*x*z, x}, {a_*x_,a_.*x_^y_.*z_, x_ } -> {a,x,y,z})", //
        "{{b,x,1,a*z}}");

    check("ReplaceList({a, b}, {___, x__, ___} -> {x})", //
        "{{a},{a,b},{b}}");

    check("ReplaceList(a + b + c, x_ + y_ -> g(x, y))", //
        "{g(a,b+c)," //
            + "g(b,a+c)," //
            + "g(c,a+b)," //
            + "g(a+b,c)," //
            + "g(a+c,b)," //
            + "g(b+c,a)}");

    check("ReplaceList(x, {x -> a, x -> b, x -> c})", //
        "{a,b,c}");
    check("Replace(x, {x -> a, x -> b, x -> c})", //
        "a");

    // operator form
    check("ReplaceList({x__, y__} -> {{x}, {y}})[{a, b, c, d}]", //
        "{{{a},{b,c,d}}," //
            + "{{a,b},{c,d}}," //
            + "{{a,b,c},{d}}}");

    check("ReplaceList({a, b, c, d, e, f}, {x__, y__} -> {{x}, {y}})", //
        "{{{a},{b,c,d,e,f}}," //
            + "{{a,b},{c,d,e,f}}," //
            + "{{a,b,c},{d,e,f}}," //
            + "{{a,b,c,d},{e,f}}," //
            + "{{a,b,c,d,e},{f}}}");

    check("Replace({a, b, c, d, e, f}, {x__, y__} -> {{x}, {y}})", //
        "{{a},{b,c,d,e,f}}");

    check("ReplaceList(a+b,(x_+y_) :> {{x},{y}})", //
        "{{{a},{b}}," //
            + "{{b},{a}}}");

    check("ReplaceList(a+b+c,(x_+y_) :> {{x},{y}})", //
        "{{{a},{b+c}}," //
            + "{{b},{a+c}}," //
            + "{{c},{a+b}}," //
            + "{{a+b},{c}}," //
            + "{{a+c},{b}}," //
            + "{{b+c},{a}}}");

    check("ReplaceList(a+b+c+d+e+f,(x_+y_+z_) :> {{x},{y},{z}})", //
        "{{{a},{b},{c+d+e+f}}," //
            + "{{a},{c},{b+d+e+f}}," //
            + "{{a},{d},{b+c+e+f}}," //
            + "{{a},{e},{b+c+d+f}}," //
            + "{{a},{f},{b+c+d+e}}," //
            + "{{b},{a},{c+d+e+f}}," //
            + "{{b},{c},{a+d+e+f}}," //
            + "{{b},{d},{a+c+e+f}}," //
            + "{{b},{e},{a+c+d+f}}," //
            + "{{b},{f},{a+c+d+e}}," //
            + "{{c},{a},{b+d+e+f}}," //
            + "{{c},{b},{a+d+e+f}}," //
            + "{{c},{d},{a+b+e+f}}," //
            + "{{c},{e},{a+b+d+f}}," //
            + "{{c},{f},{a+b+d+e}}," //
            + "{{d},{a},{b+c+e+f}}," //
            + "{{d},{b},{a+c+e+f}}," //
            + "{{d},{c},{a+b+e+f}}," //
            + "{{d},{e},{a+b+c+f}}," //
            + "{{d},{f},{a+b+c+e}}," //
            + "{{e},{a},{b+c+d+f}}," //
            + "{{e},{b},{a+c+d+f}}," //
            + "{{e},{c},{a+b+d+f}}," //
            + "{{e},{d},{a+b+c+f}}," //
            + "{{e},{f},{a+b+c+d}}," //
            + "{{f},{a},{b+c+d+e}}," //
            + "{{f},{b},{a+c+d+e}}," //
            + "{{f},{c},{a+b+d+e}}," //
            + "{{f},{d},{a+b+c+e}}," //
            + "{{f},{e},{a+b+c+d}}," //
            + "{{a},{b+c},{d+e+f}}," //
            + "{{a},{b+d},{c+e+f}}," //
            + "{{a},{b+e},{c+d+f}}," //
            + "{{a},{b+f},{c+d+e}}," //
            + "{{a},{c+d},{b+e+f}}," //
            + "{{a},{c+e},{b+d+f}}," //
            + "{{a},{c+f},{b+d+e}}," //
            + "{{a},{d+e},{b+c+f}}," //
            + "{{a},{d+f},{b+c+e}}," //
            + "{{a},{e+f},{b+c+d}}," //
            + "{{b},{a+c},{d+e+f}}," //
            + "{{b},{a+d},{c+e+f}}," //
            + "{{b},{a+e},{c+d+f}}," //
            + "{{b},{a+f},{c+d+e}}," //
            + "{{b},{c+d},{a+e+f}}," //
            + "{{b},{c+e},{a+d+f}}," //
            + "{{b},{c+f},{a+d+e}}," //
            + "{{b},{d+e},{a+c+f}}," //
            + "{{b},{d+f},{a+c+e}}," //
            + "{{b},{e+f},{a+c+d}}," //
            + "{{c},{a+b},{d+e+f}}," //
            + "{{c},{a+d},{b+e+f}}," //
            + "{{c},{a+e},{b+d+f}}," //
            + "{{c},{a+f},{b+d+e}}," //
            + "{{c},{b+d},{a+e+f}}," //
            + "{{c},{b+e},{a+d+f}}," //
            + "{{c},{b+f},{a+d+e}}," //
            + "{{c},{d+e},{a+b+f}}," //
            + "{{c},{d+f},{a+b+e}}," //
            + "{{c},{e+f},{a+b+d}}," //
            + "{{d},{a+b},{c+e+f}}," //
            + "{{d},{a+c},{b+e+f}}," //
            + "{{d},{a+e},{b+c+f}}," //
            + "{{d},{a+f},{b+c+e}}," //
            + "{{d},{b+c},{a+e+f}}," //
            + "{{d},{b+e},{a+c+f}}," //
            + "{{d},{b+f},{a+c+e}}," //
            + "{{d},{c+e},{a+b+f}}," //
            + "{{d},{c+f},{a+b+e}}," //
            + "{{d},{e+f},{a+b+c}}," //
            + "{{e},{a+b},{c+d+f}}," //
            + "{{e},{a+c},{b+d+f}},{{e},{a+d},{b+c+f}},{{e},{a+f},{b+c+d}},{{e},{b+c},{a+d+f}},{{e},{b+d},{a+c+f}},{{e},{b+f},{a+c+d}},{{e},{c+d},{a+b+f}},"
            + "{{e},{c+f},{a+b+d}},{{e},{d+f},{a+b+c}},{{f},{a+b},{c+d+e}}," //
            + "{{f},{a+c},{b+d+e}},{{f},{a+d},{b+c+e}},{{f},{a+e},{b+c+d}},{{f},{b+c},{a+d+e}}," //
            + "{{f},{b+d},{a+c+e}},{{f},{b+e},{a+c+d}},{{f},{c+d},{a+b+e}},{{f},{c+e},{a+b+d}}," //
            + "{{f},{d+e},{a+b+c}},{{a},{b+c+d},{e+f}},{{a},{b+c+e},{d+f}},{{a},{b+c+f},{d+e}}," //
            + "{{a},{b+d+e},{c+f}},{{a},{b+d+f},{c+e}},{{a},{b+e+f},{c+d}},{{a},{c+d+e},{b+f}}," //
            + "{{a},{c+d+f},{b+e}},{{a},{c+e+f},{b+d}},{{a},{d+e+f},{b+c}},{{b},{a+c+d},{e+f}}," //
            + "{{b},{a+c+e},{d+f}},{{b},{a+c+f},{d+e}},{{b},{a+d+e},{c+f}},{{b},{a+d+f},{c+e}}," //
            + "{{b},{a+e+f},{c+d}},{{b},{c+d+e},{a+f}},{{b},{c+d+f},{a+e}},{{b},{c+e+f},{a+d}}," //
            + "{{b},{d+e+f},{a+c}},{{c},{a+b+d},{e+f}},{{c},{a+b+e},{d+f}},{{c},{a+b+f},{d+e}},{{c},{a+d+e},{b+f}}," //
            + "{{c},{a+d+f},{b+e}},{{c},{a+e+f},{b+d}},{{c},{b+d+e},{a+f}},{{c},{b+d+f},{a+e}},{{c},{b+e+f},{a+d}}," //
            + "{{c},{d+e+f},{a+b}},{{d},{a+b+c},{e+f}},{{d},{a+b+e},{c+f}},{{d},{a+b+f},{c+e}},{{d},{a+c+e},{b+f}}," //
            + "{{d},{a+c+f},{b+e}},{{d},{a+e+f},{b+c}},{{d},{b+c+e},{a+f}},{{d},{b+c+f},{a+e}},{{d},{b+e+f},{a+c}}," //
            + "{{d},{c+e+f},{a+b}},{{e},{a+b+c},{d+f}},{{e},{a+b+d},{c+f}},{{e},{a+b+f},{c+d}},{{e},{a+c+d},{b+f}}," //
            + "{{e},{a+c+f},{b+d}},{{e},{a+d+f},{b+c}},{{e},{b+c+d},{a+f}},{{e},{b+c+f},{a+d}},{{e},{b+d+f},{a+c}}," //
            + "{{e},{c+d+f},{a+b}},{{f},{a+b+c},{d+e}},{{f},{a+b+d},{c+e}},{{f},{a+b+e},{c+d}},{{f},{a+c+d},{b+e}}," //
            + "{{f},{a+c+e},{b+d}},{{f},{a+d+e},{b+c}},{{f},{b+c+d},{a+e}},{{f},{b+c+e},{a+d}},{{f},{b+d+e},{a+c}}," //
            + "{{f},{c+d+e},{a+b}},{{a},{b+c+d+e},{f}},{{a},{b+c+d+f},{e}},{{a},{b+c+e+f},{d}},{{a},{b+d+e+f},{c}}," //
            + "{{a},{c+d+e+f},{b}},{{b},{a+c+d+e},{f}},{{b},{a+c+d+f},{e}},{{b},{a+c+e+f},{d}},{{b},{a+d+e+f},{c}}," //
            + "{{b},{c+d+e+f},{a}},{{c},{a+b+d+e},{f}},{{c},{a+b+d+f},{e}},{{c},{a+b+e+f},{d}},{{c},{a+d+e+f},{b}}," //
            + "{{c},{b+d+e+f},{a}},{{d},{a+b+c+e},{f}},{{d},{a+b+c+f},{e}},{{d},{a+b+e+f},{c}},{{d},{a+c+e+f},{b}}," //
            + "{{d},{b+c+e+f},{a}},{{e},{a+b+c+d},{f}},{{e},{a+b+c+f},{d}},{{e},{a+b+d+f},{c}},{{e},{a+c+d+f},{b}}," //
            + "{{e},{b+c+d+f},{a}},{{f},{a+b+c+d},{e}},{{f},{a+b+c+e},{d}},{{f},{a+b+d+e},{c}},{{f},{a+c+d+e},{b}},{{f},{b+c+d+e},{a}},{{a+b},{c},{d+e+f}},{{a+b},{d},{c+e+f}},{{a+b},{e},{c+d+f}},{{a+b},{f},{c+d+e}},{{a+c},{b},{d+e+f}},{{a+c},{d},{b+e+f}},{{a+c},{e},{b+d+f}},{{a+c},{f},{b+d+e}},{{a+d},{b},{c+e+f}},{{a+d},{c},{b+e+f}},{{a+d},{e},{b+c+f}},{{a+d},{f},{b+c+e}},{{a+e},{b},{c+d+f}},{{a+e},{c},{b+d+f}},{{a+e},{d},{b+c+f}},{{a+e},{f},{b+c+d}},{{a+f},{b},{c+d+e}},{{a+f},{c},{b+d+e}},{{a+f},{d},{b+c+e}},{{a+f},{e},{b+c+d}},{{b+c},{a},{d+e+f}},{{b+c},{d},{a+e+f}},{{b+c},{e},{a+d+f}},{{b+c},{f},{a+d+e}},{{b+d},{a},{c+e+f}},{{b+d},{c},{a+e+f}},{{b+d},{e},{a+c+f}},{{b+d},{f},{a+c+e}},{{b+e},{a},{c+d+f}},{{b+e},{c},{a+d+f}},{{b+e},{d},{a+c+f}},{{b+e},{f},{a+c+d}},{{b+f},{a},{c+d+e}},{{b+f},{c},{a+d+e}},{{b+f},{d},{a+c+e}},{{b+f},{e},{a+c+d}},{{c+d},{a},{b+e+f}},{{c+d},{b},{a+e+f}},{{c+d},{e},{a+b+f}},{{c+d},{f},{a+b+e}},{{c+e},{a},{b+d+f}},{{c+e},{b},{a+d+f}},{{c+e},{d},{a+b+f}},{{c+e},{f},{a+b+d}},{{c+f},{a},{b+d+e}},{{c+f},{b},{a+d+e}},{{c+f},{d},{a+b+e}},{{c+f},{e},{a+b+d}},{{d+e},{a},{b+c+f}},{{d+e},{b},{a+c+f}},{{d+e},{c},{a+b+f}},{{d+e},{f},{a+b+c}},{{d+f},{a},{b+c+e}},{{d+f},{b},{a+c+e}},{{d+f},{c},{a+b+e}},{{d+f},{e},{a+b+c}},{{e+f},{a},{b+c+d}},{{e+f},{b},{a+c+d}},{{e+f},{c},{a+b+d}},{{e+f},{d},{a+b+c}},{{a+b},{c+d},{e+f}},{{a+b},{c+e},{d+f}},{{a+b},{c+f},{d+e}},{{a+b},{d+e},{c+f}},{{a+b},{d+f},{c+e}},{{a+b},{e+f},{c+d}},{{a+c},{b+d},{e+f}},{{a+c},{b+e},{d+f}},{{a+c},{b+f},{d+e}},{{a+c},{d+e},{b+f}},{{a+c},{d+f},{b+e}},{{a+c},{e+f},{b+d}},{{a+d},{b+c},{e+f}},{{a+d},{b+e},{c+f}},{{a+d},{b+f},{c+e}},{{a+d},{c+e},{b+f}},{{a+d},{c+f},{b+e}},{{a+d},{e+f},{b+c}},{{a+e},{b+c},{d+f}},{{a+e},{b+d},{c+f}},{{a+e},{b+f},{c+d}},{{a+e},{c+d},{b+f}},{{a+e},{c+f},{b+d}},{{a+e},{d+f},{b+c}},{{a+f},{b+c},{d+e}},{{a+f},{b+d},{c+e}},{{a+f},{b+e},{c+d}},{{a+f},{c+d},{b+e}},{{a+f},{c+e},{b+d}},{{a+f},{d+e},{b+c}},{{b+c},{a+d},{e+f}},{{b+c},{a+e},{d+f}},{{b+c},{a+f},{d+e}},{{b+c},{d+e},{a+f}},{{b+c},{d+f},{a+e}},{{b+c},{e+f},{a+d}},{{b+d},{a+c},{e+f}},{{b+d},{a+e},{c+f}},{{b+d},{a+f},{c+e}},{{b+d},{c+e},{a+f}},{{b+d},{c+f},{a+e}},{{b+d},{e+f},{a+c}},{{b+e},{a+c},{d+f}},{{b+e},{a+d},{c+f}},{{b+e},{a+f},{c+d}},{{b+e},{c+d},{a+f}},{{b+e},{c+f},{a+d}},{{b+e},{d+f},{a+c}},{{b+f},{a+c},{d+e}},{{b+f},{a+d},{c+e}},{{b+f},{a+e},{c+d}},{{b+f},{c+d},{a+e}},{{b+f},{c+e},{a+d}},{{b+f},{d+e},{a+c}},{{c+d},{a+b},{e+f}},{{c+d},{a+e},{b+f}},{{c+d},{a+f},{b+e}},{{c+d},{b+e},{a+f}},{{c+d},{b+f},{a+e}},{{c+d},{e+f},{a+b}},{{c+e},{a+b},{d+f}},{{c+e},{a+d},{b+f}},{{c+e},{a+f},{b+d}},{{c+e},{b+d},{a+f}},{{c+e},{b+f},{a+d}},{{c+e},{d+f},{a+b}},{{c+f},{a+b},{d+e}},{{c+f},{a+d},{b+e}},{{c+f},{a+e},{b+d}},{{c+f},{b+d},{a+e}},{{c+f},{b+e},{a+d}},{{c+f},{d+e},{a+b}},{{d+e},{a+b},{c+f}},{{d+e},{a+c},{b+f}},{{d+e},{a+f},{b+c}},{{d+e},{b+c},{a+f}},{{d+e},{b+f},{a+c}},{{d+e},{c+f},{a+b}},{{d+f},{a+b},{c+e}},{{d+f},{a+c},{b+e}},{{d+f},{a+e},{b+c}},{{d+f},{b+c},{a+e}},{{d+f},{b+e},{a+c}},{{d+f},{c+e},{a+b}},{{e+f},{a+b},{c+d}},{{e+f},{a+c},{b+d}},"
            + "{{e+f},{a+d},{b+c}},{{e+f},{b+c},{a+d}},{{e+f},{b+d},{a+c}},{{e+f},{c+d},{a+b}},{{a+b},{c+d+e},{f}}," //
            + "{{a+b},{c+d+f},{e}},{{a+b},{c+e+f},{d}},{{a+b},{d+e+f},{c}},{{a+c},{b+d+e},{f}},{{a+c},{b+d+f},{e}},{{a+c},{b+e+f},{d}},{{a+c},{d+e+f},{b}},{{a+d},{b+c+e},{f}},{{a+d},{b+c+f},{e}},{{a+d},{b+e+f},{c}},{{a+d},{c+e+f},{b}},{{a+e},{b+c+d},{f}},{{a+e},{b+c+f},{d}},{{a+e},{b+d+f},{c}},{{a+e},{c+d+f},{b}},{{a+f},{b+c+d},{e}},{{a+f},{b+c+e},{d}},{{a+f},{b+d+e},{c}},{{a+f},{c+d+e},{b}},{{b+c},{a+d+e},{f}},{{b+c},{a+d+f},{e}},{{b+c},{a+e+f},{d}},{{b+c},{d+e+f},{a}},{{b+d},{a+c+e},{f}},{{b+d},{a+c+f},{e}},{{b+d},{a+e+f},{c}},{{b+d},{c+e+f},{a}},{{b+e},{a+c+d},{f}},{{b+e},{a+c+f},{d}},{{b+e},{a+d+f},{c}},{{b+e},{c+d+f},{a}},{{b+f},{a+c+d},{e}},{{b+f},{a+c+e},{d}},{{b+f},{a+d+e},{c}},{{b+f},{c+d+e},{a}},{{c+d},{a+b+e},{f}},"
            + "{{c+d},{a+b+f},{e}},{{c+d},{a+e+f},{b}},{{c+d},{b+e+f},{a}},{{c+e},{a+b+d},{f}},{{c+e},{a+b+f},{d}},{{c+e},{a+d+f},{b}},{{c+e},{b+d+f},{a}},{{c+f},{a+b+d},{e}},{{c+f},{a+b+e},{d}},{{c+f},{a+d+e},{b}},{{c+f},{b+d+e},{a}},{{d+e},{a+b+c},{f}},{{d+e},{a+b+f},{c}},{{d+e},{a+c+f},{b}},{{d+e},{b+c+f},{a}},{{d+f},{a+b+c},{e}},{{d+f},{a+b+e},{c}},{{d+f},{a+c+e},{b}},{{d+f},{b+c+e},{a}},{{e+f},{a+b+c},{d}},{{e+f},{a+b+d},{c}},{{e+f},{a+c+d},{b}},{{e+f},{b+c+d},{a}},{{a+b+c},{d},{e+f}},{{a+b+c},{e},{d+f}},{{a+b+c},{f},{d+e}},{{a+b+d},{c},{e+f}},{{a+b+d},{e},{c+f}},{{a+b+d},{f},{c+e}},{{a+b+e},{c},{d+f}},{{a+b+e},{d},{c+f}},{{a+b+e},{f},{c+d}},{{a+b+f},{c},{d+e}},{{a+b+f},{d},{c+e}},{{a+b+f},{e},{c+d}},{{a+c+d},{b},{e+f}},{{a+c+d},{e},{b+f}},{{a+c+d},{f},{b+e}},{{a+c+e},{b},{d+f}},{{a+c+e},{d},{b+f}},{{a+c+e},{f},{b+d}},{{a+c+f},{b},{d+e}},{{a+c+f},{d},{b+e}},{{a+c+f},{e},{b+d}},{{a+d+e},{b},{c+f}},{{a+d+e},{c},{b+f}},{{a+d+e},{f},{b+c}},{{a+d+f},{b},{c+e}},{{a+d+f},{c},{b+e}},{{a+d+f},{e},{b+c}},{{a+e+f},{b},{c+d}},{{a+e+f},{c},{b+d}},{{a+e+f},{d},{b+c}},{{b+c+d},{a},{e+f}},{{b+c+d},{e},{a+f}},{{b+c+d},{f},{a+e}},{{b+c+e},{a},{d+f}},{{b+c+e},{d},{a+f}},{{b+c+e},{f},{a+d}},{{b+c+f},{a},{d+e}},{{b+c+f},{d},{a+e}},{{b+c+f},{e},{a+d}},"
            + "{{b+d+e},{a},{c+f}},{{b+d+e},{c},{a+f}},{{b+d+e},{f},{a+c}},{{b+d+f},{a},{c+e}},{{b+d+f},{c},{a+e}},{{b+d+f},{e},{a+c}},{{b+e+f},{a},{c+d}},{{b+e+f},{c},{a+d}},{{b+e+f},{d},{a+c}},{{c+d+e},{a},{b+f}},{{c+d+e},{b},{a+f}},{{c+d+e},{f},{a+b}},{{c+d+f},{a},{b+e}},{{c+d+f},{b},{a+e}},{{c+d+f},{e},{a+b}},{{c+e+f},{a},{b+d}},{{c+e+f},{b},{a+d}},{{c+e+f},{d},{a+b}},{{d+e+f},{a},{b+c}},{{d+e+f},{b},{a+c}},{{d+e+f},{c},{a+b}},{{a+b+c},{d+e},{f}},{{a+b+c},{d+f},{e}},{{a+b+c},{e+f},{d}},{{a+b+d},{c+e},{f}},{{a+b+d},{c+f},{e}},{{a+b+d},{e+f},{c}},{{a+b+e},{c+d},{f}},{{a+b+e},{c+f},{d}},{{a+b+e},{d+f},{c}},{{a+b+f},{c+d},{e}},{{a+b+f},{c+e},{d}},{{a+b+f},{d+e},{c}},{{a+c+d},{b+e},{f}},{{a+c+d},{b+f},{e}},{{a+c+d},{e+f},{b}},{{a+c+e},{b+d},{f}},{{a+c+e},{b+f},{d}},{{a+c+e},{d+f},{b}},{{a+c+f},{b+d},{e}},{{a+c+f},{b+e},{d}},{{a+c+f},{d+e},{b}},{{a+d+e},{b+c},{f}},{{a+d+e},{b+f},{c}},{{a+d+e},{c+f},{b}},{{a+d+f},{b+c},{e}},{{a+d+f},{b+e},{c}},{{a+d+f},{c+e},{b}},{{a+e+f},{b+c},{d}},{{a+e+f},{b+d},{c}},{{a+e+f},{c+d},{b}},{{b+c+d},{a+e},{f}},{{b+c+d},{a+f},{e}},{{b+c+d},{e+f},{a}},{{b+c+e},{a+d},{f}},{{b+c+e},{a+f},{d}},{{b+c+e},{d+f},{a}},{{b+c+f},{a+d},{e}},{{b+c+f},{a+e},{d}},{{b+c+f},{d+e},{a}},{{b+d+e},{a+c},{f}},{{b+d+e},{a+f},{c}},{{b+d+e},{c+f},{a}},{{b+d+f},{a+c},{e}},{{b+d+f},{a+e},{c}},{{b+d+f},{c+e},{a}},{{b+e+f},{a+c},{d}},{{b+e+f},{a+d},{c}},{{b+e+f},{c+d},{a}},{{c+d+e},{a+b},{f}},{{c+d+e},{a+f},{b}},{{c+d+e},{b+f},{a}},{{c+d+f},{a+b},{e}},{{c+d+f},{a+e},{b}},{{c+d+f},{b+e},{a}},{{c+e+f},{a+b},{d}},{{c+e+f},{a+d},{b}},{{c+e+f},{b+d},{a}},{{d+e+f},{a+b},{c}},"
            + "{{d+e+f},{a+c},{b}},{{d+e+f},{b+c},{a}},{{a+b+c+d},{e},{f}},{{a+b+c+d},{f},{e}},{{a+b+c+e},{d},{f}},{{a+b+c+e},{f},{d}},{{a+b+c+f},{d},{e}},{{a+b+c+f},{e},{d}},{{a+b+d+e},{c},{f}},{{a+b+d+e},{f},{c}},"
            + "{{a+b+d+f},{c},{e}},{{a+b+d+f},{e},{c}},{{a+b+e+f},{c},{d}},{{a+b+e+f},{d},{c}},{{a+c+d+e},{b},{f}}," //
            + "{{a+c+d+e},{f},{b}},{{a+c+d+f},{b},{e}},{{a+c+d+f},{e},{b}},{{a+c+e+f},{b},{d}}," //
            + "{{a+c+e+f},{d},{b}},{{a+d+e+f},{b},{c}},{{a+d+e+f},{c},{b}},{{b+c+d+e},{a},{f}}," //
            + "{{b+c+d+e},{f},{a}},{{b+c+d+f},{a},{e}},{{b+c+d+f},{e},{a}},{{b+c+e+f},{a},{d}}," //
            + "{{b+c+e+f},{d},{a}},{{b+d+e+f},{a},{c}},{{b+d+e+f},{c},{a}},{{c+d+e+f},{a},{b}}," //
            + "{{c+d+e+f},{b},{a}}}");

    check("ReplaceList({a, b, c, d, e, f}, {x__, y__, z__} :> {{x},{y},{z}})", //
        "{{{a},{b},{c,d,e,f}}," //
            + "{{a},{b,c},{d,e,f}}," //
            + "{{a},{b,c,d},{e,f}}," //
            + "{{a},{b,c,d,e},{f}}," //
            + "{{a,b},{c},{d,e,f}}," //
            + "{{a,b},{c,d},{e,f}}," //
            + "{{a,b},{c,d,e},{f}}," //
            + "{{a,b,c},{d},{e,f}}," //
            + "{{a,b,c},{d,e},{f}}," //
            + "{{a,b,c,d},{e},{f}}}"); //

    check("ReplaceList({a, b, c, d, e, f}, {x__, y__} -> {{x}, {y}})", //
        "{{{a},{b,c,d,e,f}},{{a,b},{c,d,e,f}},{{a,b,c},{d,e,f}},{{a,b,c,d},{e,f}},{{a,b,c,d,e},{f}}}"); //
    check("Replace({a, b, c, d, e, f}, {x__, y__} -> {{x}, {y}})", //
        "{{a},{b,c,d,e,f}}");

    check("ReplaceList({x__, y__} -> {{x}, {y}}) [{a, b, c, d}]", //
        "{{{a},{b,c,d}},{{a,b},{c,d}},{{a,b,c},{d}}}");
    check("ReplaceList({a, b, c, d}, {___, x__, ___} -> {x})", //
        "{{a},{a,b},{a,b,c},{a,b,c,d},{b},{b,c},{b,c,d},{c},{c,d},{d}}");
    check("ReplaceList({a, b, b, b, c, c, a}, {___, x_, x_, ___} -> x)", //
        "{b,b,c}");
    check("ReplaceList({a, b, c, a, d, b, d}, {___, x_, y__, x_, ___} -> {x, {y}})", //
        "{{a,{b,c}},{b,{c,a,d}},{d,{b}}}");

    check("ReplaceList(a + b + c, x_ + y_ :> {x, y})", //
        "{{a,b+c},{b,a+c},{c,a+b},{a+b,c},{a+c,b},{b+c,a}}");
    check("Replace(a + b + c, x_ + y_ :> {x, y})", //
        "{a,b+c}");
  }


  @Test
  public void testReplacePartPattern() {
    check("ReplacePart({{a, b}, {c, d}},(2;;4) -> xx)", //
        "{{a,b},{c,d}}");

    // message: ReplacePart: Value of option Heads -> murks should be True, False or Automatic.
    check("ReplacePart(f(x, y), _ -> g, Heads -> murks)", //
        "ReplacePart(f(x,y),_->g,Heads->murks)");
    // operator form
    check("ReplacePart(3 -> xxx)[{a, b, c, d, e}]", //
        "{a,b,xxx,d,e}");

    check("ReplacePart(f(x, y), _ -> g, Heads -> True)", //
        "g(g,g)");

    // github #412
    check("ReplacePart({{f},{a, b, c}, {d, e}}, {_, -1} -> test)", //
        "{{test},{a,b,test},{d,test}}");
    check("ReplacePart({{-2, b, c, d}, {f, g, h}, {i, -2}}, {_, -2} -> xx)", //
        "{{-2,b,xx,d},{f,xx,h},{xx,-2}}");

    check("ReplacePart(f(x, y), _ -> g)", //
        "f(g,g)");
    check("ReplacePart(f(x, y), _ -> g, Heads -> True)", //
        "g(g,g)");

    check("ReplacePart({{a, b, c}, {d, e}, {f}}, i__ -> s(i))", //
        "{s(1),s(2),s(3)}");
    check("ReplacePart({{0, 0, 0}, {0, 0, 0}, {0, 0, 0}}, {___, 2, ___} -> x)", //
        "{{0,x,0},x,{0,x,0}}");
    check("ReplacePart({{0, 0, 0}, {0, 0, 0}, {0, 0, 0}}, {i_, i_} -> f(i))", //
        "{{f(1),0,0},{0,f(2),0},{0,0,f(3)}}");
    check("ReplacePart({a, b, c, d, e, f, g}, _?EvenQ -> xxx)", //
        "{a,xxx,c,xxx,e,xxx,g}");
    check("ReplacePart({a, b, c, d, e, f, g}, Except(1 | 3 | 5) -> xxx)", //
        "{a,xxx,c,xxx,e,xxx,xxx}");
    check("ReplacePart({a, b, c, d, e, f, g}, (1 | 3 | 5) -> xxx)", //
        "{xxx,b,xxx,d,xxx,f,g}");
    check("ReplacePart({{1, 2}, {3,4}}, {x_, x_} -> -1)", //
        "{{-1,2},{3,-1}}");


    check("ReplacePart({a, b, c}, 1 -> t)", //
        "{t,b,c}");
    check("ReplacePart({{a, b}, {c, d}}, {2, 1} -> t)", //
        "{{a,b},{t,d}}");
    check("ReplacePart({{a, b}, {c, d}}, {{2, 1} -> t, {1, 1} -> t})", //
        "{{t,b},{t,d}}");
    check("ReplacePart({a, b, c}, {{1}, {2}} -> t)", //
        "{t,t,c}");

    check("n = 1", "1");
    check("ReplacePart({a, b, c, d}, {{1}, {3}} :> n++)", //
        "{1,b,2,d}");

    check("ReplacePart({a, b, c}, 4 -> t)", //
        "{a,b,c}");
    check("ReplacePart({a, b, c}, 0 -> Times)", //
        "a*b*c");
    check("ReplacePart({a, b, c}, -1 -> t)", //
        "{a,b,t}");

    check("ReplacePart({a,b,c^n}, x+y, {{3, 2}, 2})", //
        "ReplacePart({a,b,c^3},x+y,{{3,2},2})");

    // >>>
    check("ReplacePart({a, b, c, d, e}, {3 -> u, _ -> x})", //
        "{x,x,u,x,x}");


    check("ReplacePart({a, b, c, d, e}, 3 -> xxx)", //
        "{a,b,xxx,d,e}");
    check("ReplacePart({a, b, c, d, e}, {2 -> xx, 5 -> yy})", //
        "{a,xx,c,d,yy}");
    check("ReplacePart({{a, b}, {c, d}}, {2, 1} -> xx)", //
        "{{a,b},{xx,d}}");
    check("ReplacePart({{a, b}, {c, d}}, {i_, i_} -> xx)", //
        "{{xx,b},{c,xx}}");
    check("ReplacePart({a,b,c^n}, {{3, 2} -> x + y, 2 -> b^100})", //
        "{a,b^100,c^(x+y)}");
    check("ReplacePart(3 -> xxx)[{a, b, c, d, e}]", //
        "{a,b,xxx,d,e}");

    check("ReplacePart({a, b, c, d, e, f, g}, -3 -> xxx)", //
        "{a,b,c,d,xxx,f,g}");
    check("ReplacePart({a, b, c, d, e, f, g}, {{1}, {3}, {5}} -> xxx)", //
        "{xxx,b,xxx,d,xxx,f,g}");
    check("ReplacePart({a, b, c, d, e, f, g}, (1 | 3 | 5) -> xxx)", //
        "{xxx,b,xxx,d,xxx,f,g}");
    check("ReplacePart({a, b, c, d, e, f, g}, Except[1 | 3 | 5] -> xxx)", //
        "{a,xxx,c,xxx,e,xxx,xxx}");
    check("ReplacePart({a, b, c, d, e, f, g}, _?EvenQ -> xxx)", //
        "{a,xxx,c,xxx,e,xxx,g}");
    //
    check("ReplacePart({{a, b, c}, {d, e}, {f}}, {1, _} -> xx)", //
        "{{xx,xx,xx},{d,e},{f}}");
    // github #412
    check("ReplacePart({{a, b, c}, {d, e}, {f}}, {_, -1} -> xx)", //
        "{{a,b,xx},{d,xx},{xx}}");

    check("ReplacePart(ReplacePart(a + b + c, 1 -> x), 3 -> y)", //
        "b+c+y");

    check("ReplacePart(h(a, b), {} -> x)", //
        "h(a,b)");
    check("ReplacePart(h(a, b), {{}} -> x)", //
        "x");
    check("ReplacePart(h(a, b), {{} -> x})", //
        "h(a,b)");

    check("ReplacePart(<|\"x\" -> 1, \"y\" -> 2|>, {0} -> f)", //
        "f(1,2)");
    check("ReplacePart({<|\"x\" -> 1, \"y\" -> 2|>}, {1, 1} -> g)", //
        "{<|x->g,y->2|>}");
    check("ReplacePart({<|\"x\" -> 1, \"y\" -> 2|>, <|\"x\" -> 3, \"y\" -> 4|>}, {_, \"x\"} -> f)", //
        "{<|x->f,y->2|>,<|x->f,y->4|>}");
    check("ReplacePart(<|\"x\" -> 1, \"y\" -> 2|>, {0} -> List)", //
        "{1,2}");
    check("Normal(<|\"x\" -> 1, \"y\" -> 2|>)", //
        "{x->1,y->2}");

  }

  @Test
  public void testReplacePartIntegerPositions() {
    check("ReplacePart({a, b, c}, {{1}, {2}} -> t)", //
        "{t,t,c}");

    check("ReplacePart({4,-1},-x,2)", //
        "{4,-x}");
    check("ReplacePart({4,{1,3,7,11,19}},tt,{2,5})", //
        "{4,{1,3,7,11,tt}}");

    check("ReplacePart({{a, b}, {c, d}}, {{2, 1} -> t, {1, 1} -> t})", //
        "{{t,b},{t,d}}");

    // github #135
    check("ReplacePart(f(x, y), 0 -> g, Heads -> False)", //
        "f(x,y)");
    check("ReplacePart(f(x, y), 0 -> g )", //
        "g(x,y)");
    // check("ReplacePart(f(x, y), _ -> g)", //
    // "f(g,g)");
    // check("ReplacePart(f(x, y), _ -> g, Heads -> True)", //
    // "g(g,g)");

    check("ReplacePart(<|\"x\" -> 1, \"y\" -> 2|>, {0} -> f)", //
        "f(1,2)");
    check("ReplacePart({<|\"x\" -> 1, \"y\" -> 2|>}, {1, 1} -> g)", //
        "{<|x->g,y->2|>}");

    check("ReplacePart({a, b, c}, 1 -> t)", //
        "{t,b,c}");
    check("ReplacePart({{a, b}, {c, d}}, {2, 1} -> t)", //
        "{{a,b},{t,d}}");
    check("ReplacePart({{a, b}, {c, d}}, {{2, 1} -> t, {1, 1} -> t})", //
        "{{t,b},{t,d}}");
    check("ReplacePart({a, b, c}, {{1}, {2}} -> t)", //
        "{t,t,c}");

    check("n = 1", "1");
    check("ReplacePart({a, b, c, d}, {{1}, {3}} :> n++)", //
        "{1,b,2,d}");

    check("ReplacePart({a, b, c}, 4 -> t)", //
        "{a,b,c}");
    check("ReplacePart({a, b, c}, 0 -> Times)", //
        "a*b*c");
    check("ReplacePart({a, b, c}, -1 -> t)", //
        "{a,b,t}");

    check("ReplacePart({a,b,c^n}, x+y, {{3, 2}, 2})", //
        "ReplacePart({a,b,c^3},x+y,{{3,2},2})");

    check("ReplacePart({a, b, c, d, e}, 3 -> xxx)", //
        "{a,b,xxx,d,e}");
    check("ReplacePart({a, b, c, d, e}, {2 -> xx, 5 -> yy})", //
        "{a,xx,c,d,yy}");
    check("ReplacePart({{a, b}, {c, d}}, {2, 1} -> xx)", //
        "{{a,b},{xx,d}}");
    // check("ReplacePart({{a, b}, {c, d}}, {i_, i_} -> xx)", //
    // "{{xx,b},{c,xx}}");
    check("ReplacePart({a,b,c^n}, {{3, 2} -> x + y, 2 -> b^100})", //
        "{a,b^100,c^(x+y)}");
    check("ReplacePart(3 -> xxx)[{a, b, c, d, e}]", //
        "{a,b,xxx,d,e}");

    check("ReplacePart({a, b, c, d, e, f, g}, -3 -> xxx)", //
        "{a,b,c,d,xxx,f,g}");
    check("ReplacePart({a, b, c, d, e, f, g}, {{1}, {3}, {5}} -> xxx)", //
        "{xxx,b,xxx,d,xxx,f,g}");
    // check("ReplacePart({a, b, c, d, e, f, g}, (1 | 3 | 5) -> xxx)", //
    // "{xxx,b,xxx,d,xxx,f,g}");
    // check("ReplacePart({a, b, c, d, e, f, g}, Except[1 | 3 | 5] -> xxx)", //
    // "{a,xxx,c,xxx,e,xxx,xxx}");
    // check("ReplacePart({a, b, c, d, e, f, g}, _?EvenQ -> xxx)", //
    // "{a,xxx,c,xxx,e,xxx,g}");
    // //
    // check("ReplacePart({{a, b, c}, {d, e}, {f}}, {1, _} -> xx)", //
    // "{{xx,xx,xx},{d,e},{f}}");
    // // github #412
    // check("ReplacePart({{a, b, c}, {d, e}, {f}}, {_, -1} -> xx)", //
    // "{{a,b,xx},{d,xx},{xx}}");
    //
    //
    // check("ReplacePart({<|\"x\" -> 1, \"y\" -> 2|>, <|\"x\" -> 3, \"y\" -> 4|>}, {_, \"x\"} ->
    // f)", //
    // "{<|x->f,y->2|>,<|x->f,y->4|>}");


    //
    check("ReplacePart({a, b, c, d}, 5 -> x)", //
        "{a,b,c,d}");
    check("ReplacePart(ReplacePart(a + b + c, 1 -> x), 3 -> y)", //
        "b+c+y");

    check("ReplacePart(h(a, b), {} -> x)", //
        "h(a,b)");
    check("ReplacePart(h(a, b), {{}} -> x)", //
        "x");
    check("ReplacePart(<|\"x\" -> 1, \"y\" -> 2|>, {0} -> List)", //
        "{1,2}");
    check("Normal(<|\"x\" -> 1, \"y\" -> 2|>)", //
        "{x->1,y->2}");

  }

  @Test
  public void testReplaceTransformations() {
    check("f(f(f(1))) //. f(f(x_)) :> g(g(x))", //
        "g(g(f(1)))");

    check("x + y /. x -> 3", //
        "3+y");
    check("x + y /. {x -> a, y -> b}", //
        "a+b");
    check("x + y /. {{x -> 1, y -> 2}, {x -> 4, y -> 2}}", //
        "{3,6}");
    check("Solve(x^3 - 5*x^2 + 2*x + 8 == 0, x)", //
        "{{x->-1},{x->2},{x->4}}");
    check("x^2 + 6 /. {{x->-1},{x->2},{x->4}}", //
        "{7,10,22}");
    check("{x^2, x^3, x^4} /. {x^3 -> u, x^n_ -> p(n)}", //
        "{p(2),u,p(4)}");
    check("h(x + h(y)) /. h(u_) -> u^2", //
        "(x+h(y))^2");
    check("{x^2, y^3} /. {x -> y, y -> x}", //
        "{y^2,x^3}");
    check("x^2 /. x -> (1 + y) /. y -> b", //
        "(1+b)^2");

    check("x^2 + y^6 /. {x -> 2 + a, a -> 3}", //
        "(2+a)^2+y^6");
    check("x^2 + y^6 //. {x -> 2 + a, a -> 3}", //
        "25+y^6");
    check("mylog(a*b*c*d) /. mylog(x_*y_) -> mylog(x) + mylog(y)", //
        "mylog(a)+mylog(b*c*d)");
    check("mylog(a*b*c*d) //. mylog(x_*y_) -> mylog(x) + mylog(y)", //
        "mylog(a)+mylog(b)+mylog(c)+mylog(d)");

    // check("ReplaceList({a, b, c, d}, {x__, y__} -> g({x}, {y}))", "");
    // check("", "");
    // check("", "");
    // check("", "");
  }

  @Test
  public void testExpandedExpressionPattern() {
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      check("f(c_*x_+y_,x_):= {c,x,y}", //
          "");
      check("expanded=ExpandAll((a+b+2*c+x+y+3*z)^24);", //
          "");
      // best time 29.28 s
      check("res=f(expanded,x);Length(res[[3]])", //
          "118754");
    }
  }

  @Test
  public void testPowerPattern() {
    check("foo(1/x_) := {x}", //
        "");
    check("foo(1/a)", //
        "{a}");
  }

  @Test
  public void testPatternSort() {
    check("f(___):=1;f(_,_):=2; f(1,2)", //
        "2");
  }

  @Test
  public void testHeadOfPatternObjects() {
    // the head of a pattern object is the head of its FullForm
    check("Head /@ {_, _Integer, x_, x_Symbol}", //
        "{Blank,Blank,Pattern,Pattern}");
    // a pattern with a default value is wrapped in Optional
    check("Head /@ {_., x_.}", //
        "{Optional,Optional}");
    // the anonymous sequence patterns are no Pattern
    check("Head /@ {__, ___, x__, x___}", //
        "{BlankSequence,BlankNullSequence,Pattern,Pattern}");
    check("Head /@ {OptionsPattern(), opts:OptionsPattern()}", //
        "{OptionsPattern,Pattern}");
    // Head and Part(..., 0) agree
    check("{Head(x_.), Part(x_., 0), Head(__), Part(__, 0)}", //
        "{Optional,Optional,BlankSequence,BlankSequence}");
  }

  @Test
  public void testConditionEvaluatesItsPattern() {
    // a symbol with a value in the pattern of a condition stands for its value
    check("cnd1 = cnd2; {hh(cnd2(7)) /. (hh(cnd1(u_)) /; True) :> {u}, "
        + "hh(cnd2(7)) /. hh(cnd1(u_)) :> {u}}", //
        "{{7},{7}}");
    check("Block({lvl = n}, kk(vec(r, n)) //. {kk(vec(u_, lvl)) /; True :> done})", //
        "done");
    check("FullForm(Condition(2 + 3, t))", //
        "Condition(5, t)");
    check("Hold(Condition(2 + 3, t))", //
        "Hold(2+3/;t)");
    check("cnd1 = cnd2; kk(cnd2(5)) /. {w_. kk(cnd1(u_)) /; u > 3 :> {w, u}}", //
        "{1,5}");
    // the condition of a definition still decides
    check("cnd3(x_) := x^3 /; x > 1; {cnd3(2), cnd3(1)}", //
        "{8,cnd3(1)}");
    check("cnd4(x_ /; x < 0) := -x; {cnd4(-4), cnd4(4)}", //
        "{4,cnd4(4)}");
    // a definition with a condition made by the right-hand side of another definition
    check("cnd5(n_) := (cnd6(y_ /; y > n) := y - n; cnd6(10)); {cnd5(3), cnd6(2)}", //
        "{7,cnd6(2)}");
  }

  @Test
  public void testUnevaluatedReplacement() {
    // an outer Unevaluated of the replacement is removed
    check("Hold(q) /. q :> Unevaluated(3 + 4)", //
        "Hold(3+4)");
    check("Hold(q, r) /. q :> Unevaluated(Sequence(s, t))", //
        "Hold(s,t,r)");
    check("Hold(q(5)) /. q(u_) :> Unevaluated(u * u)", //
        "Hold(5*5)");
    check("{q^3 /. q :> Unevaluated(Sequence()), g(q) /. q :> Unevaluated(3 + 4)}", //
        "{3,g(7)}");
  }

  @Test
  public void testSequencePatternsInOrderlessHeads() {
    // a named repeated pattern in a product
    check("u(1) u(2) v(3) /. (s : u(_) ..) v(_) :> Length({s})", //
        "2");
    check("u(1) v(3) /. (s : u(_) ..) v(_) :> Length({s})", //
        "1");
    check("u(1) u(2) v(3) /. s__u v(_) :> Length({s})", //
        "2");
    check("MatchQ(u(1) u(2) v(3), (s : u(_) ..) v(_))", //
        "True");
    check("SetAttributes(ord, Orderless); {ord(u(1), v(3)) /. ord(u(_) .., v(_)) -> yes, "
        + "ord(v(3), u(1), u(2)) /. ord(s : u(_) .., v(_)) :> Length({s})}", //
        "{yes,2}");
    check("SetAttributes(flo, {Flat, Orderless}); "
        + "flo(u(1), u(2), v(3)) /. flo(s : u(_) .., v(_)) :> Length({s})", //
        "2");
    // the condition of the whole left-hand side sees all the pattern variables
    check("qp(den(a__) f_ /; FreeQ(f, den)) := {{a}, f}; {qp(den(1, 2)*z), qp(den(1)*den(2))}", //
        "{{{1,2},z},qp(den(1)*den(2))}");
  }

  @Override
  public void setUp() {
    super.setUp();
    if (Config.EXPENSIVE_JUNIT_TESTS) {
      Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    }
  }


  @Test
  public void testNamedPatternBodyExtendsToTheColon() {
    // name:body takes every operator which binds tighter than :, and keeps the written order
    check("FullForm(Hold(q : _*3))", //
        "Hold(Pattern(q, Times(Blank(), 3)))");
    check("FullForm(Hold(q : _ + 7 -> w))", //
        "Hold(Rule(Pattern(q, Plus(Blank(), 7)), w))");
    check("FullForm(Hold(c + q : _^3))", //
        "Hold(Plus(c, Pattern(q, Power(Blank(), 3))))");
    check("FullForm(Hold((q : _) * 3))", //
        "Hold(Times(Pattern(q, Blank()), 3))");
    // a second : ends the body and gives the named pattern its default
    check("FullForm(Hold(w : g | h : u))", //
        "Hold(Optional(Pattern(w, Alternatives(g, h)), u))");
    check("FullForm(Hold(w : g + _ : u))", //
        "Hold(Optional(Pattern(w, Plus(g, Blank())), u))");
    check("FullForm(Hold(w : g + k_ : u))", //
        "Hold(Optional(Pattern(w, Plus(g, Pattern(k, Blank()))), u))");
    // inside brackets the : belongs to the inner pattern again
    check("FullForm(Hold(w : {g + _ : u}))", //
        "Hold(Pattern(w, List(Plus(g, Optional(Blank(), u)))))");
    check("FullForm(Hold(g | h : u))", //
        "Hold(Alternatives(g, Pattern(h, u)))");
  }

  @Test
  public void testNamedPatternWithDefaultMatches() {
    check("$nd(w : _Integer | _Rational : 5) := {w}; {$nd(), $nd(2/3), $nd(z)}", //
        "{{5},{2/3},$nd(z)}");
    check("$ne(w : _ + 2) := {w}; {$ne(m + 2), $ne(m)}", //
        "{{2+m},$ne(m)}");
    check("{3 + r, s} /. (w : _ + 3) :> g(w)", //
        "{g(3+r),s}");
    // the default is taken also where the named pattern doesn't match it
    check("$nf(w : p | q : r) := k(w); {$nf(), $nf(q), $nf(s)}", //
        "{k(r),k(q),$nf(s)}");
  }

  @Test
  public void testPatternOperandsInInputForm() {
    // named patterns and patterns with a default are put in parentheses as operands
    check("ToString(Hold(k_Real | k_Integer, _Real | _Integer, (k__) * (m_), w : _*3, k_?g * 2, _. * 2, Optional(_, 3) | 4, k_ != 3, !k_), InputForm)", //
        "Hold((k_Real)|(k_Integer),_Real|_Integer,(k__)*(m_),w:_*3,(k_)?g*2,(_.)*2,(_:3)|4,(k_)!=3,!(k_))");
  }

  @Test
  public void testRepeatedInInputForm() {
    // p.. and p... are postfix operators: an operand of lower precedence is parenthesized
    check("ToString(Hold(Repeated(p -> q), RepeatedNull(p :> q), Repeated(p | q), Repeated(r : {_}), "
        + "Repeated(g(r)), Repeated(r_), Repeated(p + q), w : Repeated(p -> q)), InputForm)", //
        "Hold((p->q)..,(p:>q)...,(p|q)..,(r:{_})..,g(r)..,(r_)..,p + q..,w:(p->q)..)");
    // a repetition with limits keeps them
    check("ToString(Hold(Repeated(p, {2, 4}), Repeated(p, 3), RepeatedNull(p, 2), Repeated(p, {3})), InputForm)", //
        "Hold(Repeated(p,{2,4}),Repeated(p,3),RepeatedNull(p,2),Repeated(p,{3}))");
    // a blank is separated from the dots, which would read as an optional blank _. otherwise
    check("ToString(Hold(Repeated(_), RepeatedNull(__), Repeated(_Real), RepeatedNull(r_)), InputForm)", //
        "Hold(_ ..,__ ...,_Real..,(r_)...)");
    // an optional pattern binds weaker than the dots and is parenthesized
    check("ToString(Hold(Repeated(Optional(u_)), RepeatedNull(Optional(_, 2))), InputForm)", //
        "Hold((u_.)..,(_:2)...)");
    check("h = Hold(Repeated(_), RepeatedNull(___)); ToExpression(ToString(h, InputForm)) === h", //
        "True");
    // the printed pattern reads back as the same pattern
    check("h = Hold(Repeated(p -> q), RepeatedNull(p | q), Repeated(r_), Repeated(p, {2, 4}), "
        + "w : Repeated(p :> q)); ToExpression(ToString(h, InputForm)) === h", //
        "True");
    check("pat = ToExpression(ToString(Hold({Repeated(_Integer -> _Real)}), InputForm))[[1]]; "
        + "{MatchQ({1 -> 2.0, 3 -> 4.0}, pat), MatchQ({1 -> 2}, pat)}", //
        "{True,False}");
  }

  @Test
  public void testPatternComputedFromHeldPatterns() {
    // a pattern which is the value of a computation on held patterns is matched as that value
    check("{MatchQ({2}, Hold({_Integer})[[1]]), MatchQ({2.5}, Hold({_Integer})[[1]])}", //
        "{True,False}");
    check("Cases({1, b, 2.5, 3}, ReleaseHold(HoldForm(_Integer)))", //
        "{1,3}");
    check("Count({u(1), u(2), w(3)}, First(Hold(u(_))))", //
        "2");
    // a pattern as it is written is not evaluated
    check("pv(x_) := 0; {MatchQ(Unevaluated(pv(7)), pv(_)), MatchQ(Hold(pv(1)), Hold(pv(_)))}", //
        "{True,True}");
  }

  @Test
  public void testNamedDefaultWithInnerPatternNames() {
    // the default isn't taken without a match where the pattern has names of its own
    check("$ng(w : (u_ + 1) : 7) := {w, u}; $ng()", //
        "$ng()");
  }

  @Test
  public void testConditionsUpToPatternNames() {
    // a definition whose condition differs only in the names of its patterns replaces the old one
    check("q1(u_) /; u > 2 := 1; q1(v_) /; v > 2 := 2; DownValues(q1)", //
        "{HoldPattern(q1(v_)/;v>2):>2}");
    check("Do(With({k = k}, q2(u_, v_) /; u == k && v > 0 := k), {k, 3}); "
        + "q2(r_, s_) /; r == 2 && s > 0 := two; {Length(DownValues(q2)), q2(2, 1), q2(3, 1)}", //
        "{3,two,3}");
    // the conditions name the patterns in another order: two rules
    check("q3(u_, v_) /; u > v := 1; q3(v_, u_) /; u > v := 2; {q3(5, 1), q3(1, 5)}", //
        "{1,2}");
    // a condition which differs in a symbol which is no pattern
    check("q4(u_) /; u > c1 := 1; q4(v_) /; v > c2 := 2; Length(DownValues(q4))", //
        "2");
    // a condition inside With or Module: the scope and the condition decide, not the value
    check("q7(u_) := With({c = 2}, u /; u > c); q7(v_) := With({c = 2}, -v /; v > c); "
        + "q7(w_) := With({d = 2}, w /; w > d); {Length(DownValues(q7)), q7(5)}", //
        "{2,-5}");
    check("q8(u_) := Module({c = 2}, u /; u > c); q8(v_) := Module({c = 2}, -v /; v > c); "
        + "Length(DownValues(q8))", //
        "1");
    check("q9(u_) := With({c = 2}, u /; u > c); q9(v_) := With({c = 2}, -v /; v < c); "
        + "Length(DownValues(q9))", //
        "2");
  }

  /**
   * A rule whose left-hand side has an alternative which did not match, or an Except, decides the
   * condition of its right-hand side too.
   */
  @Test
  public void testRHSConditionWithAlternativesOrExcept() {
    check("Replace(pz(a), x : (_pz | _qz) :> (x /; False))", //
        "pz(a)");
    check("Replace(pz(a), (u_pz | v_qz) :> (zz /; True))", //
        "zz");
    check("Replace(pz(a), (u_pz | v_qz) :> (zz /; False))", //
        "pz(a)");
    check("Replace(pz(a), x : Except(_qz) :> (x /; False))", //
        "pz(a)");
    check("{pz(a), qz(b), 3} /. x : (_pz | _qz) :> With({r = {x}}, r /; True)", //
        "{{pz(a)},{qz(b)},3}");
    check("{pz(1), pz(2)} /. x : (_pz | _qz) :> With({r = x[[1]]}, r /; r > 1)", //
        "{pz(1),2}");
  }

  /** A pattern test sees an argument g(1) of a OneIdentity symbol g as it is, not as 1. */
  @Test
  public void testPatternTestOneIdentityArgument() {
    check("SetAttributes(oig, {Flat, OneIdentity})", //
        "");
    check("h(oig(1)) /. h(x_?NumberQ) :> {x}", //
        "h(oig(1))");
    check("MatchQ(oig(1), _?NumberQ)", //
        "False");
    check("MatchQ(oig(1), _?(Head(#) === oig &))", //
        "True");
    // a flat part bound to x is still its bare argument
    check("oig(a, b) /. oig(a, x_?(Head(#) === Symbol &)) :> {x}", //
        "{b}");
    // a definition oigs(b_?NumberQ) := oigs(oig(b)) ends at oigs(oig(1))
    check("oigs(b_?NumberQ) := oigs(oig(b))", //
        "");
    check("oigs(1)", //
        "oigs(oig(1))");
  }

  /** A pattern built again from the same expression matches as it did the first time. */
  @Test
  public void testPatternRebuiltFromSameExpression() {
    check("Table(MatchQ(-Infinity, Infinity | -Infinity | _Integer), {3})", //
        "{True,True,True}");
    check("ginf(n_ /; MatchQ(n, Infinity | -Infinity | _Integer)) := {n}", //
        "");
    check("{ginf(-Infinity), ginf(-Infinity), ginf(4), ginf(-Infinity)}", //
        "{{-Infinity},{-Infinity},{4},{-Infinity}}");
    check("Table(MatchQ(5, 2 + 3 | _String), {2})", //
        "{True,True}");
  }

  /** Longest(p..) matches like p.., with as many repetitions as the rest leaves. */
  @Test
  public void testLongestRepeated() {
    check("MatchQ({lr(1), lr(2)}, {Longest(lr(_Integer) ..)})", //
        "True");
    check("MatchQ({lr(1)}, {Longest(c : lr(_Integer | _Real) ..)})", //
        "True");
    check("{lr(1), lr(2), lr(3), q} /. {Longest(c : lr(_) ..), r___} :> {{c}, {r}}", //
        "{{lr(1),lr(2),lr(3)},{q}}");
    check("{lr(1), lr(2), lr(3)} /. {Shortest(c : lr(_) ..), r___} :> {{c}, {r}}", //
        "{{lr(1)},{lr(2),lr(3)}}");
    check("lrt(b___, z, Longest(c : lr(_) ..), f___) := -lrt(b, c, z, f)", //
        "");
    check("lrt(z, lr(1), lr(2), w)", //
        "-lrt(lr(1),lr(2),z,w)");
  }

  /** A form whose patterns are only data of a matching function is evaluated before it matches. */
  @Test
  public void testFormWithConsumedPattern() {
    check("Switch({}, {7}, seven, {} && !FreeQ({pq(0, 0)}, pq(0, _)), empty, _, other)", //
        "empty");
    check("MatchQ({}, {} && !FreeQ({pq(0, 0)}, pq(0, _)))", //
        "True");
    check("Switch(5, Count({pq(1), pq(2)}, pq(_)) + 3, five, _, other)", //
        "five");
    // an active pattern beside it keeps the form a pattern
    check("MatchQ({2, False}, {x_Integer, FreeQ({pq(0)}, pq(_))})", //
        "True");
    check("Switch(f(1, 2), f(x_, y_) /; x < y, xbelowy, _, other)", //
        "xbelowy");
  }

  /** A rule Verbatim(e) -> v with a pattern-free e replaces e like e -> v. */
  @Test
  public void testVerbatimLiteralRule() {
    check("f(k*mv(p + q)) /. Verbatim(mv(p + q)) -> 1", //
        "f(k)");
    check("{mv(r), mv(s)} /. Dispatch({Verbatim(mv(r)) -> 1, Verbatim(mv(s)) -> 2})", //
        "{1,2}");
    // a Verbatim pattern matches only itself
    check("{x_, k} /. Verbatim(x_) -> 1", //
        "{1,k}");
    check("(k*mv(r)) /. Verbatim(x_) -> 1", //
        "k*mv(r)");
  }

  @Test
  public void testPatternTestWithInnerPatterns() {
    // the test of the second element contains patterns of its own; it must see the second element
    check("MatchQ({5,2}, {_?OddQ, _?(MatchQ({#,2*#},{_,4})&)})", //
        "True");
    check("Select(Range(12), MatchQ({#, Mod(#,3)}, {_?EvenQ, _?(MatchQ(#, 1|2)&)})&)", //
        "{2,4,8,10}");
    check("ReplaceList({4,5,6}, {___, x_?(MatchQ(#, 5|6)&), ___} :> x)", //
        "{5,6}");
  }

  /** The head test of a blank is evaluated, outside of Hold. */
  @Test
  public void testBlankHeadTestEvaluated() {
    check("{Attributes(Blank),Attributes(BlankSequence),Attributes(BlankNullSequence)}", //
        "{{Protected},{Protected},{Protected}}");
    check("Blank(Head(u))", //
        "_Symbol");
    check("MatchQ(u,Blank(Head(u)))", //
        "True");
    check("MatchQ(17,Pattern(n,Blank(Head(23))))", //
        "True");
    check("MatchQ({3,5},{BlankSequence(Head(2))})", //
        "True");
    check("Hold(Blank(Head(u)))", //
        "Hold(_Head(u))");
    // With and Module reach the head test
    check("With({v=4/9},MatchQ(v,Blank(Head(v))))", //
        "True");
    check("With({v=4/9},Hold(Blank(Head(v))))", //
        "Hold(_Head(4/9))");
    // a stored blank sees a later value or definition in its head test
    check("lst={Blank(g9(1)),x}; g9(1):=Integer; lst", //
        "{_Integer,x}");
    check("MatchQ({3,x},lst)", //
        "True");
    check("lst2={Blank(q(u)),x};u=5;lst2", //
        "{_q(5),x}");
    check("lst3={Pattern(y,Blank(r(v))),x};v=7;lst3", //
        "{y_r(7),x}");
  }
}
