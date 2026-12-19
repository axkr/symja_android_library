package org.matheclipse.parser.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.matheclipse.parser.client.Parser;
import org.matheclipse.parser.client.ParserConfig;
import org.matheclipse.parser.client.ast.ASTNode;

/** Tests parser function for SimpleParserFactory */
class ParserTestCase {
  static Parser PARSE_UNRELAXED = new Parser();

  @Test
  void testParser() {
    ASTNode obj = PARSE_UNRELAXED.parse("-a-b*c!!+d");
    assertEquals("Plus(Plus(Times(-1, a), Times(-1, Times(b, Factorial2(c)))), d)", obj.toString());
  }

  @Test
  void testRepeatedPrefixNot() {
    // in front of an operand the token !! is two negations, after an operand it is Factorial2
    assertEquals("Not(Not(p))", PARSE_UNRELAXED.parse("!!p").toString());
    assertEquals("Not(Not(Not(q)))", PARSE_UNRELAXED.parse("!!!q").toString());
    assertEquals("Not(Not(Not(Not(r))))", PARSE_UNRELAXED.parse("!!!!r").toString());
    assertEquals("Not(Not(Unequal(u, v)))", PARSE_UNRELAXED.parse("!!u != v").toString());
    assertEquals("Or(Not(Not(u)), v)", PARSE_UNRELAXED.parse("!!u || v").toString());
    assertEquals("Not(Not(Factorial2(k)))", PARSE_UNRELAXED.parse("!!k!!").toString());
    assertEquals("Times(Factorial2(m), w)", PARSE_UNRELAXED.parse("m!!w").toString());
    assertEquals("Times(Factorial2(m), Not(Not(w)))",
        PARSE_UNRELAXED.parse("m!! * !!w").toString());
    assertEquals("g(Not(Not(s)), Factorial2(t))", PARSE_UNRELAXED.parse("g[!!s, t!!]").toString());
    Parser relaxed = new Parser(true);
    assertEquals("Not(Not(p))", relaxed.parse("!!p").toString());
    assertEquals("f(Not(Not(Not(q))))", relaxed.parse("f(!!!q)").toString());
  }

  @Test
  void testParser0() {
    ASTNode obj = PARSE_UNRELAXED.parse("(#^3)&[x][y,z].{a,b,c}");
    assertEquals("Dot(Function(Power(Slot(1), 3))[x][y, z], List(a, b, c))", obj.toString());
  }

  @Test
  void testParser1() {
    ASTNode obj = PARSE_UNRELAXED.parse("Integrate[Sin[x]^2+3*x^4, x]");
    assertEquals("Integrate(Plus(Power(Sin(x), 2), Times(3, Power(x, 4))), x)", obj.toString());
  }

  @Test
  void testParser2() {
    ASTNode obj = PARSE_UNRELAXED.parse("a[][0][1]f[[x]]");
    assertEquals("Times(a()[0][1], Part(f, x))", obj.toString());
  }

  @Test
  void testParser3() {
    Parser p = new Parser();
    ASTNode obj = p.parse("f[y,z](a+b+c)");
    assertEquals("Times(f(y, z), Plus(a, b, c))", obj.toString());
  }

  @Test
  void testParser4() {
    ASTNode obj = PARSE_UNRELAXED.parse("$a=2");
    assertEquals("Set($a, 2)", obj.toString());
  }

  @Test
  void testParser5() {
    if (!ParserConfig.EXPLICIT_TIMES_OPERATOR) {
      ASTNode obj = PARSE_UNRELAXED.parse("4.7942553860420304E-1");
      assertEquals("Plus(Times(4.7942553860420304, E), Times(-1, 1))", obj.toString());

      obj = PARSE_UNRELAXED.parse("4.7942553860420304 * E - 1");
      assertEquals("Plus(Times(4.7942553860420304, E), Times(-1, 1))", obj.toString());
    } else {
      ASTNode obj = PARSE_UNRELAXED.parse("4.7942553860420304E-1");
      assertEquals("4.7942553860420304E-1", obj.toString());
    }
  }

  @Test
  void testParser6() {
    ASTNode obj = PARSE_UNRELAXED.parse("a+%%%+%3*4!");
    assertEquals("Plus(a, Out(-3), Times(Out(3), Factorial(4)))", obj.toString());
  }

  @Test
  void testParser7() {
    Exception e = assertThrows(Exception.class, () -> {
      PARSE_UNRELAXED.parse("a+%%%+%3*:=4!");
    });
    assertEquals("Syntax error in line: 1 - Operator: := is no prefix operator.\n"
        + "a+%%%+%3*:=4!\n" + "          ^", e.getMessage());
  }

  @Test
  void testParser8() {
    ASTNode obj = PARSE_UNRELAXED.parse("-42424242424242424242");
    assertEquals("-42424242424242424242", obj.toString());
  }

  @Test
  void testParser9() {
    ASTNode obj = PARSE_UNRELAXED.parse("-42424242424242424242.125");
    assertEquals("-42424242424242424242.125", obj.toString());
  }

  @Test
  void testParser10() {
    ASTNode obj = PARSE_UNRELAXED.parse("-3/4");
    assertEquals("-3/4", obj.toString());
  }

  @Test
  void testParser11() {
    ASTNode obj = PARSE_UNRELAXED.parse("-(3/4)");
    assertEquals("-3/4", obj.toString());
  }

  @Test
  void testParser12() {
    ASTNode obj = PARSE_UNRELAXED.parse("-(Pi/4)");
    assertEquals("Times(-1, Times(1/4, Pi))", obj.toString());
  }

  @Test
  void testParser13() {
    ASTNode obj = PARSE_UNRELAXED.parse("a*b*c*d");
    assertEquals("Times(a, b, c, d)", obj.toString());
  }

  @Test
  void testParser14() {
    ASTNode obj = PARSE_UNRELAXED.parse("-a-b*c!!+d");
    assertTrue(obj.dependsOn("d"));
    assertFalse(obj.dependsOn("x"));
  }

  @Test
  void testParser15() {
    ASTNode obj = PARSE_UNRELAXED.parse(
        "Integrate[Sin[a_.*x_]^n_IntegerQ, x_Symbol]:= -Sin[a*x]^(n-1)*Cos[a*x]/(n*a)+(n-1)/n*Integrate[Sin[a*x]^(n-2),x]/;Positive[n]&&FreeQ[a,x]");
    assertEquals(
        "SetDelayed(Integrate(Power(Sin(Times(a_., x_)), n_IntegerQ), x_Symbol), Condition(Plus(Times(Times(-1, Power(Sin(Times(a, x)), Plus(n, Times(-1, 1)))), Times(Cos(Times(a, x)), Power(Times(n, a), -1))), Times(Times(Plus(n, Times(-1, 1)), Power(n, -1)), Integrate(Power(Sin(Times(a, x)), Plus(n, Times(-1, 2))), x))), And(Positive(n), FreeQ(a, x))))",
        obj.toString());
  }

  @Test
  void testParser16() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[[1,2]]");
    assertEquals("Part(f, 1, 2)", obj.toString());
    obj = PARSE_UNRELAXED.parse("f[[1]][[2]]");
    assertEquals("Part(Part(f, 1), 2)", obj.toString());
    obj = PARSE_UNRELAXED.parse("f[[1,2,f[x]]]");
    assertEquals("Part(f, 1, 2, f(x))", obj.toString());
    obj = PARSE_UNRELAXED.parse("f[[1]][[2]][[f[x]]]");
    assertEquals("Part(Part(Part(f, 1), 2), f(x))", obj.toString());
  }

  @Test
  void testParser17() {
    ASTNode obj = PARSE_UNRELAXED.parse("\\[Alpha]+\\[Alpha]*f[\\[CapitalSHacek]]");
    assertEquals("Plus(α, Times(α, f(Š)))", obj.toString());
  }

  @Test
  void testParser18() {
    ASTNode obj = PARSE_UNRELAXED.parse("(a+b)[x]");
    assertEquals("Plus(a, b)[x]", obj.toString());
  }

  @Test
  void testParser19() {
    ASTNode obj = PARSE_UNRELAXED.parse("B[[;; 2]]");
    assertEquals("Part(B, Span(1, 2))", obj.toString());
  }

  @Test
  void testParser20() {
    ASTNode obj = PARSE_UNRELAXED.parse("B[[;;, 2]]");
    assertEquals("Part(B, Span(1, All), 2)", obj.toString());
  }

  @Test
  void testParser21a() {
    ASTNode obj = PARSE_UNRELAXED.parse("B[[ ;;1;;-1]]");
    assertEquals("Part(B, Span(1, 1, -1))", obj.toString());
  }

  @Test
  void testParser21b() {
    ASTNode obj = PARSE_UNRELAXED.parse("B[[3;;1;;-1]]");
    assertEquals("Part(B, Span(3, 1, -1))", obj.toString());
  }

  @Test
  void testParser21c() {
    ASTNode obj = PARSE_UNRELAXED.parse("B[[;;;;-1]]");
    assertEquals("Part(B, Span(1, All, -1))", obj.toString());
  }

  @Test
  void testParserFunction() {
    Parser p = new Parser(true);
    ASTNode obj = p.parse("#^2-3#-1&");
    assertEquals(
        "Function(Plus(Plus(Power(Slot(1), 2), Times(-1, Times(3, Slot(1)))), Times(-1, 1)))",
        obj.toString());
  }

  @Test
  void testParser22() {
    ASTNode obj = PARSE_UNRELAXED.parse("a+b;");
    assertEquals("CompoundExpression(Plus(a, b), Null)", obj.toString());
  }

  @Test
  void testParser23() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[x]*f''[x]");
    assertEquals("Times(f(x), Derivative(2)[f][x])", obj.toString());
  }

  @Test
  void testParser24() {
    ASTNode obj = PARSE_UNRELAXED.parse("x'[t] == 10*(y[t] - x[t])");
    assertEquals("Equal(Derivative(1)[x][t], Times(10, Plus(y(t), Times(-1, x(t)))))",
        obj.toString());
  }

  @Test
  void testPartOfADerivative() {
    // a part may follow the primes, and primes may follow a part
    ASTNode obj = PARSE_UNRELAXED.parse("g[u]'[[2]]");
    assertEquals("Part(Derivative(1)[g(u)], 2)", obj.toString());
    obj = PARSE_UNRELAXED.parse("g'[[2]][v]");
    assertEquals("Part(Derivative(1)[g], 2)[v]", obj.toString());
    obj = PARSE_UNRELAXED.parse("g[u][[2]]''[v]");
    assertEquals("Derivative(2)[Part(g(u), 2)][v]", obj.toString());
  }

  @Test
  void testParser25() {
    ASTNode obj = PARSE_UNRELAXED.parse("Int[f_'[x_]*g_[x_] + f_[x_]*g_'[x_],x_Symbol]");
    assertEquals(
        "Int(Plus(Times(Derivative(1)[f_][x_], g_(x_)), Times(f_(x_), Derivative(1)[g_][x_])), x_Symbol)",
        obj.toString());
  }

  @Test
  void testParser26() {
    Parser p = new Parser(false, true);
    List<ASTNode> obj = p.parseScript("	SumSimplerAuxQ[u_,v_] :=\n" + "			  v=!=0 && \n"
        + "			  NonnumericFactors[u]===NonnumericFactors[v] &&\n"
        + "			  (NumericFactor[u]/NumericFactor[v]<-1/2 || NumericFactor[u]/NumericFactor[v]==-1/2 && NumericFactor[u]<0)\n"
        + "\n" + "");
    assertEquals(
        "[SetDelayed(SumSimplerAuxQ(u_, v_), And(UnsameQ(v, 0), SameQ(NonnumericFactors(u), NonnumericFactors(v)), Or(Less(Times(NumericFactor(u), Power(NumericFactor(v), -1)), -1/2), And(Equal(Times(NumericFactor(u), Power(NumericFactor(v), -1)), -1/2), Less(NumericFactor(u), 0)))))]",
        obj.toString());
  }

  @Test
  void testParser27() {
    Parser p = new Parser(false, true);
    List<ASTNode> obj = p.parseScript("\n" + "TryTanhSubst[u_,x_Symbol] :=\n"
        + "  FalseQ[FunctionOfLinear[u,x]] &&\n"
        + "  Not[MatchQ[u,r_.*(s_+t_)^n_. /; IntegerQ[n] && n>0]] &&\n"
        + "(*Not[MatchQ[u,Log[f_[x]^2] /; SinhCoshQ[f]]]  && *)\n"
        + "  Not[MatchQ[u,Log[v_]]]  &&\n"
        + "  Not[MatchQ[u,1/(a_+b_.*f_[x]^n_) /; SinhCoshQ[f] && IntegerQ[n] && n>2]] &&\n"
        + "  Not[MatchQ[u,f_[m_.*x]*g_[n_.*x] /; IntegersQ[m,n] && SinhCoshQ[f] && SinhCoshQ[g]]] &&\n"
        + "  Not[MatchQ[u,r_.*(a_.*s_^m_)^p_ /; FreeQ[{a,m,p},x] && Not[m===2 && (s===Sech[x] || s===Csch[x])]]] &&\n"
        + "  u===ExpandIntegrand[u,x]\n" + "\n" + "TryPureTanhSubst[u_,x_Symbol] :=\n"
        + "  Not[MatchQ[u,Log[v_]]]  &&\n"
        + "  Not[MatchQ[u,ArcTanh[a_.*Tanh[v_]] /; FreeQ[a,x]]] &&\n"
        + "  Not[MatchQ[u,ArcTanh[a_.*Coth[v_]] /; FreeQ[a,x]]] &&\n"
        + "  Not[MatchQ[u,ArcCoth[a_.*Tanh[v_]] /; FreeQ[a,x]]] &&\n"
        + "  Not[MatchQ[u,ArcCoth[a_.*Coth[v_]] /; FreeQ[a,x]]] &&\n"
        + "  u===ExpandIntegrand[u,x]\n" + "\n" + "");
    assertEquals(
        "[SetDelayed(TryTanhSubst(u_, x_Symbol), And(FalseQ(FunctionOfLinear(u, x)), Not(MatchQ(u, Condition(Times(r_., Power(Plus(s_, t_), n_.)), And(IntegerQ(n), Greater(n, 0))))), Not(MatchQ(u, Log(v_))), Not(MatchQ(u, Condition(Power(Plus(a_, Times(b_., Power(f_(x), n_))), -1), And(SinhCoshQ(f), IntegerQ(n), Greater(n, 2))))), Not(MatchQ(u, Condition(Times(f_(Times(m_., x)), g_(Times(n_., x))), And(IntegersQ(m, n), SinhCoshQ(f), SinhCoshQ(g))))), Not(MatchQ(u, Condition(Times(r_., Power(Times(a_., Power(s_, m_)), p_)), And(FreeQ(List(a, m, p), x), Not(And(SameQ(m, 2), Or(SameQ(s, Sech(x)), SameQ(s, Csch(x))))))))), SameQ(u, ExpandIntegrand(u, x)))), SetDelayed(TryPureTanhSubst(u_, x_Symbol), And(Not(MatchQ(u, Log(v_))), Not(MatchQ(u, Condition(ArcTanh(Times(a_., Tanh(v_))), FreeQ(a, x)))), Not(MatchQ(u, Condition(ArcTanh(Times(a_., Coth(v_))), FreeQ(a, x)))), Not(MatchQ(u, Condition(ArcCoth(Times(a_., Tanh(v_))), FreeQ(a, x)))), Not(MatchQ(u, Condition(ArcCoth(Times(a_., Coth(v_))), FreeQ(a, x)))), SameQ(u, ExpandIntegrand(u, x))))]",
        obj.toString());
  }

  @Test
  void testParser28() {
    Parser p = new Parser(false, true);
    List<ASTNode> list = p.parseScript("\n" + "TrigSimplifyAux[u_] := u\n" + "\n" + "\n"
        + "(* ::Section::Closed:: *)\n" + "(*Factoring functions*)\n" + "\n" + "\n"
        + "(* ::Subsection::Closed:: *)\n" + "(*ContentFactor*)\n" + "\n" + "\n"
        + "(* ContentFactor[expn] returns expn with the content of sum factors factored out. *)\n"
        + "(* Basis: a*b+a*c == a*(b+c) *)\n" + "ContentFactor[expn_] :=\n"
        + "  TimeConstrained[ContentFactorAux[expn],2.0,expn];\n" + "\n"
        + "ContentFactorAux[expn_] :=\n" + "  If[AtomQ[expn],\n" + "    expn,\n"
        + "  If[IntegerPowerQ[expn],\n"
        + "    If[SumQ[expn[[1]]] && NumericFactor[expn[[1,1]]]<0,\n"
        + "      (-1)^expn[[2]] * ContentFactorAux[-expn[[1]]]^expn[[2]],\n"
        + "    ContentFactorAux[expn[[1]]]^expn[[2]]],\n" + "  If[ProductQ[expn],\n"
        + "    Module[{num=1,tmp},\n"
        + "    tmp=Map[Function[If[SumQ[#] && NumericFactor[#[[1]]]<0, num=-num; ContentFactorAux[-#], ContentFactorAux[#]]], expn];\n"
        + "    num*UnifyNegativeBaseFactors[tmp]],\n" + "  If[SumQ[expn],\n"
        + "    With[{lst=CommonFactors[Apply[List,expn]]},\n"
        + "    If[lst[[1]]===1 || lst[[1]]===-1,\n" + "      expn,\n"
        + "    lst[[1]]*Apply[Plus,Rest[lst]]]],\n" + "  expn]]]]\n" + "\n" + "");
    assertEquals(3, list.size());
    assertEquals(
        "CompoundExpression(SetDelayed(ContentFactor(expn_), TimeConstrained(ContentFactorAux(expn), 2.0, expn)), Null)",
        list.get(1).toString());
  }

  @Test
  void testParser29() {
    ASTNode obj = PARSE_UNRELAXED.parse("FracPart[m_*u_,n_:1]");
    assertEquals("FracPart(Times(m_, u_), Optional(n_, 1))", obj.toString());
  }

  @Test
  void testParse30() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[x,y,]");
    assertEquals("f(x, y, Null)", obj.toString());
  }

  @Test
  void testParser31() {
    ASTNode obj = PARSE_UNRELAXED.parse("#1.#123");
    assertEquals("Dot(Slot(1), Slot(123))", obj.toString());
  }

  @Test
  void testSlotNameIsString() {
    // #name is Slot["name"], the key of an association and no symbol
    ASTNode obj = PARSE_UNRELAXED.parse("#height");
    assertEquals(org.matheclipse.parser.client.ast.StringNode.class,
        ((org.matheclipse.parser.client.ast.FunctionNode) obj).get(1).getClass());
    assertEquals("Greater(Slot(height), 3)", PARSE_UNRELAXED.parse("#height > 3").toString());
  }

  @Test
  void testSlotSpaceBeforeName() {
    // a slot number or name follows the # directly; after a space it is a factor
    ASTNode obj = PARSE_UNRELAXED.parse("# Transpose[m] + #b + ## 4 + #7");
    assertEquals("Plus(Times(Slot(1), Transpose(m)), Slot(b), Times(SlotSequence(1), 4), Slot(7))",
        obj.toString());
  }

  @Test
  void testNumberAppliedHead() {
    ASTNode obj = PARSE_UNRELAXED.parse("Head[12[a, b]] + 3 x");
    assertEquals("Plus(Head(12(a, b)), Times(3, x))", obj.toString());
  }

  @Test
  void testEmptyPartBrackets() {
    ASTNode obj = PARSE_UNRELAXED.parse("m[[]][[3, 1]] + n[[]]");
    assertEquals("Plus(Part(Part(m), 3, 1), Part(n))", obj.toString());
  }

  @Test
  void testParser32() {
    ASTNode obj = PARSE_UNRELAXED.parse("(-1)^(a) (b)");
    assertEquals("Times(Power(-1, a), b)", obj.toString());
  }

  @Test
  void testParser33() {
    ASTNode obj = PARSE_UNRELAXED.parse(
        "Int[(u_)*(y_)^(m_.), x_Symbol] := With[{q = DerivativeDivides[y, u, x]}, Simp[(q*y^(m + 1))/(m + 1), x] /;  !FalseQ[q]] /; FreeQ[m, x] && NeQ[m, -1]");
    assertEquals(
        "SetDelayed(Int(Times(u_, Power(y_, m_.)), x_Symbol), Condition(With(List(Set(q, DerivativeDivides(y, u, x))), Condition(Simp(Times(Times(q, Power(y, Plus(m, 1))), Power(Plus(m, 1), -1)), x), Not(FalseQ(q)))), And(FreeQ(m, x), NeQ(m, -1))))",
        obj.toString());
  }

  @Test
  void testParse33() {
    ASTNode obj = PARSE_UNRELAXED.parse("f@ g@ h");
    assertEquals("f(g(h))", obj.toString());
  }

  @Test
  void testParse34() {
    // http://oeis.org/A005132
    ASTNode obj = PARSE_UNRELAXED.parse(
        "a = {1}; Do[ If[ a[ [ -1 ] ] - n > 0 && Position[ a, a[ [ -1 ] ] - n ] == {}, a = Append[ a, a[ [ -1 ] ] - n ], a = Append[ a, a[ [ -1 ] ] + n ] ], {n, 2, 70} ]; a");
    assertEquals(
        "CompoundExpression(Set(a, List(1)), Do(If(And(Greater(Plus(Part(a, -1), Times(-1, n)), 0), Equal(Position(a, Plus(Part(a, -1), Times(-1, n))), List())), Set(a, Append(a, Plus(Part(a, -1), Times(-1, n)))), Set(a, Append(a, Plus(Part(a, -1), n)))), List(n, 2, 70)), a)",
        obj.toString());
  }

  @Test
  void testParse35() {
    // http://oeis.org/A005132
    ASTNode obj = PARSE_UNRELAXED.parse("	If[!MatchQ[#,_\\[Rule]_],\n"
        + "       Message[Caller::\"UnknownOption\",#];\n" + "       (*else*),\n"
        + "       pos=Position[FullOptions,{#[[1]],_,_}];\n" + "       If[Length[pos]\\[Equal]0,\n"
        + "         Message[Caller::\"UnknownOption\",#]\n" + "         (*else*),\n"
        + "         FullOptions[[pos[[1,1]],3]]=#[[2]]\n" + "         ];\n" + "       ];");
    assertEquals(
        "CompoundExpression(If(Not(MatchQ(Slot(1), Rule(_, _))), CompoundExpression(Message(MessageName(Caller, UnknownOption), Slot(1)), Null), CompoundExpression(Set(pos, Position(FullOptions, List(Part(Slot(1), 1), _, _))), If(Equal(Length(pos), 0), Message(MessageName(Caller, UnknownOption), Slot(1)), Set(Part(FullOptions, Part(pos, 1, 1), 3), Part(Slot(1), 2))), Null)), Null)",
        obj.toString());
  }

  @Test
  void testParse36() {
    // System.out.println(Character.isUnicodeIdentifierPart('\u221E'));
    ASTNode obj = PARSE_UNRELAXED.parse("\u221E");
    assertEquals("Infinity", obj.toString());
  }

  @Test
  void testParse37() {
    ASTNode obj = PARSE_UNRELAXED.parse("      Do[\n" + "        serh=SeriesHead[ser,\\[Omega]];\n"
        + "        \n" + "        (* check for series term that run out of precision *)\n"
        + "        If[FreeQ[serh,HoldPattern[SeriesData[_,_,{},_,_,_]]],\n"
        + "          (* No: done. *)\n" + "          Break[];\n" + "          ];\n"
        + "        ,{i,1,30}\n" + "        ]");
    assertEquals(
        "Do(CompoundExpression(Set(serh, SeriesHead(ser, ω)), If(FreeQ(serh, HoldPattern(SeriesData(_, _, List(), _, _, _))), CompoundExpression(Break(), Null)), Null), List(i, 1, 30))",
        obj.toString());
  }

  @Test
  void testParse38() {
    ASTNode obj = PARSE_UNRELAXED
        .parse("MakeGraph[Range[26],\n" + "                            Mod[#1-#2, 26] == 1 ||\n"
            + "                                (-1)^#1Mod[#1-#2, 26] == 11 ||\n"
            + "                                (-1)^#1Mod[#1-#2, 26] == 7&,\n"
            + "                            Type -> Directed]");
    assertEquals(
        "MakeGraph(Range(26), Function(Or(Equal(Mod(Plus(Slot(1), Times(-1, Slot(2))), 26), 1), Equal(Times(Power(-1, Slot(1)), Mod(Plus(Slot(1), Times(-1, Slot(2))), 26)), 11), Equal(Times(Power(-1, Slot(1)), Mod(Plus(Slot(1), Times(-1, Slot(2))), 26)), 7))), Rule(Type, Directed))",
        obj.toString());
  }

  @Test
  void testParse39() {
    ASTNode obj =
        PARSE_UNRELAXED.parse("While[i\\[LessEqual]Length[asympt] && asympt[[i,2]]\\[Equal]0,i++]");
    assertEquals(
        "While(And(LessEqual(i, Length(asympt)), Equal(Part(asympt, i, 2), 0)), Increment(i))",
        obj.toString());
  }

  @Test
  void testParse40() {
    ASTNode obj = PARSE_UNRELAXED.parse("ff/: Power[ff, i_Integer] = {i}");
    assertEquals("TagSet(ff, Power(ff, i_Integer), List(i))", obj.toString());
  }

  @Test
  void testParse41() {
    ASTNode obj = PARSE_UNRELAXED.parse("ff/: Power[ff, i_Integer] := {i}");
    assertEquals("TagSetDelayed(ff, Power(ff, i_Integer), List(i))", obj.toString());
  }

  @Test
  void testParse42() {
    ASTNode obj = PARSE_UNRELAXED.parse("m_.k_+b_.");
    assertEquals("Plus(Times(m_., k_), b_.)", obj.toString());
  }

  @Test
  void testParse43() {
    ASTNode obj = PARSE_UNRELAXED.parse("MakeAssocList[u_,x_Symbol,alst_List:{}] ");
    assertEquals("MakeAssocList(u_, x_Symbol, Optional(alst_List, List()))", obj.toString());
  }

  @Test
  void testParser44() {
    ASTNode obj = PARSE_UNRELAXED.parse("-1<0<=a<4<5<b<10<11");
    assertEquals(
        "Inequality(-1, Less, 0, LessEqual, a, Less, 4, Less, 5, Less, b, Less, 10, Less, 11)",
        obj.toString());
  }

  @Test
  void testParser45() {
    ASTNode obj = PARSE_UNRELAXED.parse("\"array\"[x] ");
    assertEquals("array(x)", obj.toString());
  }

  @Test
  void testParser46() {
    ASTNode obj = PARSE_UNRELAXED.parse("{a,b,c}[x] ");
    assertEquals("List(a, b, c)[x]", obj.toString());
  }

  @Test
  void testParser47() {
    ASTNode obj = PARSE_UNRELAXED.parse("123456789012345678901234567890");
    assertEquals("123456789012345678901234567890", obj.toString());
  }

  @Test
  void testParser48a() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[;;; ]]");
    assertEquals("FullForm(Hold(CompoundExpression(Span(1, All), Null)))", obj.toString());
  }

  @Test
  void testParser48b() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[abc;;; ]]");
    assertEquals("FullForm(Hold(CompoundExpression(Span(abc, All), Null)))", obj.toString());
  }

  @Test
  void testParser48c() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[abc;;;d ]]");
    assertEquals("FullForm(Hold(CompoundExpression(Span(abc, All), d)))", obj.toString());
  }

  @Test
  void testParseOnlyOperatorOwnsSpan() {
    // an operator which binds looser than ;; and is only read, not printed, takes the span as its
    // right operand like any other
    assertEquals("VerticalSeparator(u, Span(v, w))",
        PARSE_UNRELAXED.parse("uv;;w").toString());
    assertEquals("Conditioned(u, Span(v, 2))", PARSE_UNRELAXED.parse("uv;;2").toString());
    assertEquals("NotVerticalBar(u, Span(v, w))",
        PARSE_UNRELAXED.parse("uv;;w").toString());
    // one which binds tighter than ;; stays inside its first part
    assertEquals("Span(Conjugate(u), w)", PARSE_UNRELAXED.parse("u;;w").toString());
  }

  @Test
  void testParser49() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[abc;;;;; ]]");
    assertEquals("FullForm(Hold(CompoundExpression(Times(Span(abc, All), Span(1, All)), Null)))",
        obj.toString());
  }

  @Test
  void testParser50() {
    ASTNode obj =
        PARSE_UNRELAXED.parse("FullForm[Hold[{a, b, c, d, e, f, g, h, i, j, k}[[3 ;; -3 ;; 2]]]]");
    assertEquals("FullForm(Hold(Part(List(a, b, c, d, e, f, g, h, i, j, k), Span(3, -3, 2))))",
        obj.toString());
  }

  @Test
  void testParser51() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[UT[n, ttt\\[Lambda]abc0]]]");
    assertEquals("FullForm(Hold(UT(n, tttλabc0)))", obj.toString());
  }

  @Test
  void testParser52() {
    ASTNode obj = PARSE_UNRELAXED.parse("FullForm[Hold[{1, 2, 3, 4, 5}[[;; ;; -1]]]]");
    assertEquals("FullForm(Hold(Part(List(1, 2, 3, 4, 5), Span(1, All, -1))))", obj.toString());
  }

  @Test
  void testParser53() {
    ASTNode obj = PARSE_UNRELAXED.parse("opts : OptionsPattern[]");
    assertEquals("Pattern(opts, OptionsPattern())", obj.toString());
  }

  @Test
  void testParser54() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[x_, opts : OptionsPattern[]]");
    assertEquals("f(x_, Pattern(opts, OptionsPattern()))", obj.toString());
  }

  @Test
  void testParser55() {
    ASTNode obj = PARSE_UNRELAXED.parse("a:b:c:d");
    assertEquals("Optional(Pattern(a, b), Pattern(c, d))", obj.toString());
  }

  @Test
  void testParser56() {
    // see https://github.com/halirutan/Wolfram-Language-IntelliJ-Plugin-Archive/issues/166
    ASTNode obj = PARSE_UNRELAXED.parse("x y : z");
    assertEquals("Times(x, Pattern(y, z))", obj.toString());
  }

  @Test
  void testParser57() {
    // see https://github.com/halirutan/Wolfram-Language-IntelliJ-Plugin-Archive/issues/166
    ASTNode obj = PARSE_UNRELAXED.parse("x y_ : z");
    assertEquals("Times(x, Optional(y_, z))", obj.toString());
  }

  @Test
  void testParser58() {
    ASTNode obj = PARSE_UNRELAXED.parse("StringContainsQ[\"bcde\", \"c\" ~~ __ ~~ \"t\"]");
    assertEquals("StringContainsQ(bcde, StringExpression(c, __, t))", obj.toString());
  }

  @Test
  void testParser59() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[t_] = Simplify[ r'[t] / Norm[ r'[t] ], t ∈ Reals];");
    assertEquals(
        "CompoundExpression(Set(f(t_), Simplify(Times(Derivative(1)[r][t], Power(Norm(Derivative(1)[r][t]), -1)), Element(t, Reals))), Null)",
        obj.toString());
  }

  @Test
  void testParser60() {
    ASTNode obj = PARSE_UNRELAXED.parse("x[ [ ] ]");
    assertEquals("Part(x)", obj.toString());
  }

  @Test
  void testParser61() {
    ASTNode obj = PARSE_UNRELAXED.parse("(a+i*b^2+k*c^3+d)");
    assertEquals("Plus(a, Times(i, Power(b, 2)), Times(k, Power(c, 3)), d)", obj.toString());
  }

  @Test
  void testParser62() {
    ASTNode obj = PARSE_UNRELAXED.parse("\\[Theta] = 4");
    assertEquals("Set(θ, 4)", obj.toString());
  }

  @Test
  void testParser63() {
    // \[DifferentialD] is a prefix operator, so it cannot be followed by "= 4".
    // Mathematica reports the same situation with the `sntxf` message.
    Exception e = assertThrows(Exception.class, () -> {
      PARSE_UNRELAXED.parse("\\[DifferentialD] = 4");
    });
    assertEquals(
        "Syntax error in line: 1 - Operator: = is no prefix operator.\n" + "\uF74C = 4\n" + "  ^",
        e.getMessage());
  }

  @Test
  void testParser64() {
    ASTNode obj =
        PARSE_UNRELAXED.parse("test = \" \\[Theta] is using {\\\"1\\\", \\\"2\\\"} instead.\"");
    assertEquals("Set(test,  θ is using {\"1\", \"2\"} instead.)", obj.toString());
  }

  @Test
  void testParser65() {
    ASTNode obj = PARSE_UNRELAXED.parse("2.2250738585072014`*^-308");
    assertEquals("2.2250738585072014E-308", obj.toString());
  }

  @Test
  void testParser66() {
    ASTNode obj = PARSE_UNRELAXED.parse("a~b~c");
    assertEquals("b(a, c)", obj.toString());
  }

  @Test
  void testParser67() {
    ASTNode obj = PARSE_UNRELAXED.parse("a~b~c~d~e");
    assertEquals("d(b(a, c), e)", obj.toString());
  }

  @Test
  void testParser68() {
    ASTNode obj = PARSE_UNRELAXED.parse("8 + 1*^-28");
    assertEquals("Plus(8, 1/10000000000000000000000000000)", obj.toString());

    obj = PARSE_UNRELAXED.parse("6*^0");
    assertEquals("6", obj.toString());

    obj = PARSE_UNRELAXED.parse("6*^-1");
    assertEquals("3/5", obj.toString());

    obj = PARSE_UNRELAXED.parse("6*^3");
    assertEquals("6000", obj.toString());
  }

  @Test
  void testIntegerTimesPowerOf10() {
    // n*^e is one exact number, not the product n*10^e
    ASTNode obj = PARSE_UNRELAXED.parse("{7*^4, -4*^2, 25*^-2, 40*^-1, 3*^+2}");
    assertEquals("List(70000, -400, 1/4, 4, 300)", obj.toString());
    obj = PARSE_UNRELAXED.parse("f[9*^1, x]");
    assertEquals("f(90, x)", obj.toString());
  }

  @Test
  void testControlCharacterLetters() {
    // a C0 control character which is neither white space nor the bell character is a letter
    ASTNode obj = PARSE_UNRELAXED.parse("{u -> 5" + (char) 30 + "}");
    assertEquals("List(Rule(u, Times(5, " + (char) 30 + ")))", obj.toString());
    obj = PARSE_UNRELAXED.parse("a" + (char) 2 + "b");
    assertEquals("a" + (char) 2 + "b", obj.toString());
    obj = PARSE_UNRELAXED.parse("a" + (char) 12 + "b");
    assertEquals("Times(a, b)", obj.toString());
  }

  @Test
  void testParser69() {
    ASTNode obj =
        PARSE_UNRELAXED.parse("4.60421677720057651458449514482636628606`20.6008566975056");
    assertEquals("4.60421677720057651458449514482636628606`20.6008566975056", obj.toString());

    obj = PARSE_UNRELAXED.parse("2/3 + Pi + 5.5`30");
    assertEquals("Plus(2/3, Pi, 5.5`30)", obj.toString());
  }

  @Test
  void testParser70() {
    ASTNode obj = PARSE_UNRELAXED.parse("Plot3D[Sin[x*y],{x,-1.5`,1.5`},{y,-1.5`,1.5`}]");
    assertEquals("Plot3D(Sin(Times(x, y)), List(x, -1.5, 1.5), List(y, -1.5, 1.5))",
        obj.toString());
  }

  @Test
  void testParser71() {
    ASTNode obj = PARSE_UNRELAXED.parse("  \n" + "a = f[Rule, {#, RandomReal[1, Length[#]]}]&[\n"
        + "Flatten[constants[[All,2]]]" + "\n]");
    assertEquals(
        "Set(a, Function(f(Rule, List(Slot(1), RandomReal(1, Length(Slot(1))))))[Flatten(Part(constants, All, 2))])",
        obj.toString());
  }

  @Test
  void testParser72() {
    ASTNode obj = PARSE_UNRELAXED
        .parse("  \n" + "	constantRules = f[Rule, {#, RandomReal[1, Length[#]]}]&[\n"
            + "		Flatten[constants[[All,2]]]\n" + "	]");
    assertEquals(
        "Set(constantRules, Function(f(Rule, List(Slot(1), RandomReal(1, Length(Slot(1))))))[Flatten(Part(constants, All, 2))])",
        obj.toString());
  }

  @Test
  void testParser73() {
    ASTNode obj = PARSE_UNRELAXED.parse("y:r_^n_");
    // Pattern[y,Power[Pattern[r,Blank[]],Pattern[n,Blank[]]]]
    assertEquals("Pattern(y, Power(r_, n_))", obj.toString());
  }

  @Test
  void testParser74() {
    ASTNode obj = PARSE_UNRELAXED.parse("Cases[e, y:(a_. x + b_.)^n_ /; FreeQ[{a,b}, x] ]");
    // Cases[e,Condition[Pattern[y,Power[Plus[Times[Optional[Pattern[a,Blank[]]],x],Optional[Pattern[b,Blank[]]]],Pattern[n,Blank[]]]],FreeQ[List[a,b],x]]]
    assertEquals(
        "Cases(e, Condition(Pattern(y, Power(Plus(Times(a_., x), b_.), n_)), FreeQ(List(a, b), x)))",
        obj.toString());
  }

  @Test
  void testParser75() {
    ASTNode obj = PARSE_UNRELAXED.parse("Cases[e, t:{__Integer} :> t^2]");
    assertEquals("Cases(e, RuleDelayed(Pattern(t, List(__Integer)), Power(t, 2)))", obj.toString());
  }

  // Hold[Cases[e, y:(a_. x + b_.)^n_ /; FreeQ[{a,b}, x] && Head[n] == Rational :> {y, a x + b,
  // Numerator[n], Denominator[n], a, b}, {0, Infinity}]]//FullForm
  @Test
  void testParser76() {
    ASTNode obj = PARSE_UNRELAXED.parse(
        "Cases[e, y:(a_. x + b_.)^n_ /;  FreeQ[{a,b}, x] && Head[n] == Rational :> {y, a x + b, Numerator[n], Denominator[n], a, b}, {0, Infinity}]");
    assertEquals(
        "Cases(e, RuleDelayed(Condition(Pattern(y, Power(Plus(Times(a_., x), b_.), n_)), And(FreeQ(List(a, b), x), Equal(Head(n), Rational))), List(y, Plus(Times(a, x), b), Numerator(n), Denominator(n), a, b)), List(0, Infinity))",
        obj.toString());
  }

  @Test
  void testParser77() {
    ASTNode obj = PARSE_UNRELAXED.parse("a_+b:Power[c_,_Rational]");
    assertEquals("Plus(a_, Pattern(b, Power(c_, _Rational)))", obj.toString());
  }

  @Test
  void testParser78() {
    ASTNode obj = PARSE_UNRELAXED.parse("WordBoundary ~~ x:DigitCharacter.. ~~ WordBoundary");
    assertEquals(
        "StringExpression(WordBoundary, Pattern(x, Repeated(DigitCharacter)), WordBoundary)",
        obj.toString());
  }

  @Test
  void testParser79() {
    ASTNode obj = PARSE_UNRELAXED.parse(" (* a test *) ");
    assertEquals("Null", obj.toString());
  }

  @Test
  void testParser80() {
    ASTNode obj = PARSE_UNRELAXED.parse(" 2 *(* a test *) 4");
    assertEquals("Times(2, 4)", obj.toString());
  }

  @Test
  void testParser81() {
    ASTNode obj = PARSE_UNRELAXED.parse("x|->(x^3)");
    assertEquals("Function(x, Power(x, 3))", obj.toString());
  }

  @Test
  void testParser82() {
    ASTNode obj = PARSE_UNRELAXED.parse("x \\[Function] (x^3)");
    assertEquals("Function(x, Power(x, 3))", obj.toString());
  }

  @Test
  void testParser83() {
    ASTNode obj = PARSE_UNRELAXED.parse(
        "ProductLog/:ProductLog[k_,z_]/;NumericQ[k]&&!IntegerQ[k]:=WrightOmega[Log[z]+2 Pi I k]");
    assertEquals(
        "TagSetDelayed(ProductLog, Condition(ProductLog(k_, z_), And(NumericQ(k), Not(IntegerQ(k)))), WrightOmega(Plus(Log(z), Times(Times(Times(2, Pi), I), k))))",
        obj.toString());
  }

  @Test
  void testParser84() {
    ASTNode obj = PARSE_UNRELAXED.parse("x \\[LessEqual] (x^3)");
    assertEquals("LessEqual(x, Power(x, 3))", obj.toString());
  }

  @Test
  void testParser85() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[,b,c]");
    assertEquals("f(Null, b, c)", obj.toString());
  }

  @Test
  void testParser86() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[a, ,c]");
    assertEquals("f(a, Null, c)", obj.toString());
  }

  @Test
  void testParser87() {
    ASTNode obj = PARSE_UNRELAXED.parse("f[a,b,]");
    assertEquals("f(a, b, Null)", obj.toString());
  }


  @Test
  void testParser88() {
    ASTNode obj = PARSE_UNRELAXED.parse("∀a");
    assertEquals("ForAll(a)", obj.toString());
  }

  @Test
  void testNamedPatternWithADefault() {
    // `name : pattern : default` is one optional argument that also carries a name. It is what
    // every argument of the WLJS notebook's CreateUType is declared with, and it used to parse
    // into a Pattern with three arguments, which is nothing.
    ASTNode obj = PARSE_UNRELAXED.parse("b : _Symbol : B0");
    assertEquals("Optional(Pattern(b, _Symbol), B0)", obj.toString());
  }

  @Test
  void testADefaultAfterAPatternTest() {
    // the test of a PatternTest binds tighter than the `:` of a default, so the default belongs
    // to the pattern and not to the test
    ASTNode obj = PARSE_UNRELAXED.parse("b : _Symbol?tq : B0");
    assertEquals("Optional(Pattern(b, PatternTest(_Symbol, tq)), B0)", obj.toString());
    // without a name the `:` names the test, and inside brackets the outer name does not count
    obj = PARSE_UNRELAXED.parse("_Symbol?tq : B0");
    assertEquals("PatternTest(_Symbol, Pattern(tq, B0))", obj.toString());
    obj = PARSE_UNRELAXED.parse("b : g[_?tq : B0]");
    assertEquals("Pattern(b, g(PatternTest(_, Pattern(tq, B0))))", obj.toString());
    obj = PARSE_UNRELAXED.parse("h::tg:w");
    assertEquals("MessageName(h, Pattern(tg, w))", obj.toString());
  }

  @Test
  void testADefaultBeforeARule() {
    // the default of a blank ends before a rule, a condition and a string expression
    ASTNode obj = PARSE_UNRELAXED.parse("k_:2 :> k^2");
    assertEquals("RuleDelayed(Optional(k_, 2), Power(k, 2))", obj.toString());
    obj = PARSE_UNRELAXED.parse("k_Integer:f[3] -> k");
    assertEquals("Rule(Optional(k_Integer, f(3)), k)", obj.toString());
    obj = PARSE_UNRELAXED.parse("_:0 -> c");
    assertEquals("Rule(Optional(_, 0), c)", obj.toString());
    obj = PARSE_UNRELAXED.parse("k_:2 /; k < 5");
    assertEquals("Condition(Optional(k_, 2), Less(k, 5))", obj.toString());
  }

  @Test
  void testADefaultAfterAlternatives() {
    // ...and it belongs to the whole alternative, not to its last branch
    ASTNode obj = PARSE_UNRELAXED.parse("i : _Symbol | _Function : Auto");
    assertEquals("Optional(Pattern(i, Alternatives(_Symbol, _Function)), Auto)", obj.toString());
    ASTNode bare = PARSE_UNRELAXED.parse("_Symbol | _Function : Auto");
    assertEquals("Optional(Alternatives(_Symbol, _Function), Auto)", bare.toString());
  }

  /**
   * A <code>'</code> binds looser than prefix <code>++</code>/<code>--</code>, <code>@</code>,
   * <code>/@</code> and <code>!</code>, which it differentiates as a whole, and tighter than
   * <code>^</code> and the arithmetic operators, which take the derivative as their operand.
   */
  @Test
  void testDerivativeAfterPrefixIncrement() {
    assertEquals("Derivative(1)[PreIncrement(g)]", PARSE_UNRELAXED.parse("++g'").toString());
    assertEquals("Derivative(2)[PreDecrement(y)][t]",
        PARSE_UNRELAXED.parse("--y''[t]").toString());
    assertEquals("PreIncrement(Derivative(1)[g])", PARSE_UNRELAXED.parse("++(g')").toString());
    assertEquals("Increment(Derivative(1)[g])", PARSE_UNRELAXED.parse("g'++").toString());
    assertEquals("Times(-1, Derivative(1)[g])", PARSE_UNRELAXED.parse("-g'").toString());
    assertEquals("Derivative(1)[h(g)]", PARSE_UNRELAXED.parse("h@g'").toString());
    assertEquals("Derivative(1)[Map(h, g)]", PARSE_UNRELAXED.parse("h/@g'").toString());
    assertEquals("Derivative(1)[Factorial(n)]", PARSE_UNRELAXED.parse("n!'").toString());
    assertEquals("Power(u, Derivative(1)[v])", PARSE_UNRELAXED.parse("u^v'").toString());
  }

  /** <code>//=</code> binds looser than <code>&amp;</code> and tighter than <code>//</code>. */
  @Test
  void testApplyToPrecedence() {
    assertEquals("ApplyTo(y, Function(g))", PARSE_UNRELAXED.parse("y //= g &").toString());
    assertEquals("Function(ApplyTo(y, g))", PARSE_UNRELAXED.parse("(y //= g) &").toString());
    assertEquals("ApplyTo(AddTo(u, v), g)", PARSE_UNRELAXED.parse("u += v //= g").toString());
    assertEquals("h(ApplyTo(y, g))", PARSE_UNRELAXED.parse("y //= g // h").toString());
  }

  /** <code>===</code> and <code>=!=</code> bind looser than the comparisons. */
  @Test
  void testSameQLooserThanComparisons() {
    assertEquals("SameQ(p, Equal(q, r))", PARSE_UNRELAXED.parse("p === q == r").toString());
    assertEquals("SameQ(Equal(p, q), r)", PARSE_UNRELAXED.parse("p == q === r").toString());
    assertEquals("UnsameQ(p, Less(q, r))", PARSE_UNRELAXED.parse("p =!= q < r").toString());
    assertEquals("And(SameQ(p, q), r)", PARSE_UNRELAXED.parse("p === q && r").toString());
  }

  /**
   * A derivative followed by a juxtaposed factor: the climb over the operators used to stop after
   * the derivative, so f'[x] g'[x] was a syntax error and f'[x] == g'[x] h[x] the product
   * (f'[x] == g'[x])*h[x].
   */
  @Test
  void testDerivativeFollowedByFactor() {
    ASTNode obj = PARSE_UNRELAXED.parse("f'[x] g'[x] == 1");
    assertEquals("Equal(Times(Derivative(1)[f][x], Derivative(1)[g][x]), 1)", obj.toString());
    obj = PARSE_UNRELAXED.parse("f'[x] == g'[x] h[x]");
    assertEquals("Equal(Derivative(1)[f][x], Times(Derivative(1)[g][x], h(x)))", obj.toString());
    obj = PARSE_UNRELAXED.parse("y[x] y'''[x] == y'[x] y''[x]");
    assertEquals(
        "Equal(Times(y(x), Derivative(3)[y][x]), Times(Derivative(1)[y][x], Derivative(2)[y][x]))",
        obj.toString());
    obj = PARSE_UNRELAXED.parse("f'[x]^2 + 2 g'[x] - g[x] h'[x]");
    assertEquals(
        "Plus(Plus(Power(Derivative(1)[f][x], 2), Times(2, Derivative(1)[g][x])), Times(-1, Times(g(x), Derivative(1)[h][x])))",
        obj.toString());
  }

  @Test
  void testLetterLikeNamedCharacters() {
    // letter-like named characters are used in symbol names like letters
    assertEquals("\u2205", PARSE_UNRELAXED.parse("\\[EmptySet]").toString());
    assertEquals("f(x, \u25E6)", PARSE_UNRELAXED.parse("f[x, \\[EmptySmallCircle]]").toString());
    assertEquals("x\u2205", PARSE_UNRELAXED.parse("x\\[EmptySet]").toString());
    assertEquals("Set(\uF7B5x, 3)",
        PARSE_UNRELAXED.parse("\\[DoubleStruckCapitalR]x = 3").toString());
    assertEquals("Times(\uF6E6, \u2127)",
        PARSE_UNRELAXED.parse("\\[DoubleStruckA] \\[Mho]").toString());
    // these keep their meaning
    assertEquals("Degree", PARSE_UNRELAXED.parse("\\[Degree]").toString());
    assertEquals("Infinity", PARSE_UNRELAXED.parse("\\[Infinity]").toString());
    assertEquals("DiscreteRatio(x)", PARSE_UNRELAXED.parse("\\[DiscreteRatio] x").toString());
  }

  @Test
  void testUnknownLongname() {
    // the name is the text up to "]", or up to the end of the line or string
    assertUnknownLongname("Fake", "\\[Fake]");
    assertUnknownLongname("Fake", "f[\"\\[Fake]\"]");
    assertUnknownLongname("Alpha\\", "f[\\[Alpha\\]]");
    assertUnknownLongname("Theta", "\\[Theta");
  }

  private static void assertUnknownLongname(String name, String input) {
    Exception e = assertThrows(Exception.class, () -> PARSE_UNRELAXED.parse(input));
    assertTrue(e.getMessage().startsWith(
        "Syntax error in line: 1 - Unknown unicode longname " + name + ".\n"), e.getMessage());
  }

  @Test
  void testBracketingBarsAndPostfixParts() {
    ASTNode obj = PARSE_UNRELAXED.parse("\uF603u, v\uF604 + \uF605w\uF606");
    assertEquals("Plus(BracketingBar(u, v), DoubleBracketingBar(w))", obj.toString());
    obj = PARSE_UNRELAXED.parse("m\uF3C7[[1, 2]]");
    assertEquals("Part(Transpose(m), 1, 2)", obj.toString());
  }

  @Test
  void testIntegralWithDifferentialD() {
    ASTNode obj = PARSE_UNRELAXED.parse("a + \u222B Sin[x] y \uF74Cx");
    assertEquals("Plus(a, Integrate(Times(Sin(x), y), x))", obj.toString());
    obj = PARSE_UNRELAXED.parse("u \uF7D9 v \u2A75 w");
    assertEquals("Equal(u, v, w)", obj.toString());
  }

  @Test
  void testLetterLikeTableMatchesScannerData() throws java.io.IOException {
    // Characters.isLetterLike() is the is-letter-like column of Mathics3-scanner's
    // named-characters.yml, apart from the characters which have another meaning here
    java.util.Set<String> otherMeaning = new java.util.HashSet<>(java.util.Arrays.asList(
        "DiscreteRatio", "CapitalDifferentialD", "Section", "Infinity", "Degree", "ExponentialE",
        "ImaginaryI", "ImaginaryJ"));
    java.util.Map<String, java.util.Map<String, Object>> data;
    try (java.io.InputStream in =
        getClass().getClassLoader().getResourceAsStream("data/named-characters.yml")) {
      data = new org.yaml.snakeyaml.Yaml().load(in);
    }
    java.util.TreeSet<Character> expected = new java.util.TreeSet<>();
    for (java.util.Map.Entry<String, java.util.Map<String, Object>> entry : data.entrySet()) {
      java.util.Map<String, Object> properties = entry.getValue();
      Object unicode = properties.get("wl-unicode");
      if (Boolean.TRUE.equals(properties.get("is-letter-like")) && unicode instanceof String
          && ((String) unicode).length() == 1 && ((String) unicode).charAt(0) >= 128
          && !otherMeaning.contains(entry.getKey())) {
        expected.add(((String) unicode).charAt(0));
      }
    }
    // \[Bullet], \[Sun], \[Moon], the planets and the signs of the zodiac are letters as well
    expected.add('\u2022');
    expected.add('\u2609');
    for (char ch = '\u263E'; ch <= '\u2653'; ch++) {
      expected.add(ch);
    }
    java.util.TreeSet<Character> actual = new java.util.TreeSet<>();
    for (char ch = 128; ch < Character.MAX_VALUE; ch++) {
      if (org.matheclipse.parser.client.Characters.isLetterLike(ch)) {
        actual.add(ch);
      }
    }
    assertEquals(expected, actual);
  }

  @Test
  void testSpanBeforeCompoundExpression() {
    ASTNode obj = PARSE_UNRELAXED.parse("Hold[a ;; b; d]");
    assertEquals("Hold(CompoundExpression(Span(a, b), d))", obj.toString());
    obj = PARSE_UNRELAXED.parse("x = a ;; b ;; c; d");
    assertEquals("CompoundExpression(Set(x, Span(a, b, c)), d)", obj.toString());
    obj = PARSE_UNRELAXED.parse("f[;; b; d]");
    assertEquals("f(CompoundExpression(Span(1, b), d))", obj.toString());
  }

  @Test
  void testLargeExponentLiteralIsDeferred() {
    ASTNode obj = PARSE_UNRELAXED.parse("2*^200001");
    assertEquals("Times(2, Power(10, 200001))", obj.toString());
  }
}
