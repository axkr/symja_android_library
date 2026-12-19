package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.io.PrintStream;
import java.io.StringWriter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.util.WriterOutputStream;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAssociation;

public class AssociationTest extends ExprEvaluatorTestCase {

  @Test
  public void testScopedRuleValuesPreserveAssociationKeys() {
    check("With({h=f}, <|\"Rule\" -> (h(1) -> g(1))|>)", //
        "<|Rule->f(1)->g(1)|>");
    check("Module({x=2}, <|\"Rule\" -> (f(x) -> g(x))|>)", //
        "<|Rule->f(2)->g(2)|>");
    // Exercise both the first changed value and subsequent writes to the same copy.
    check("With({x=3}, <|\"same\"->0, \"first\"->(f(x)->g(x)), "
        + "\"second\"->(h(x):>k(x))|>)", //
        "<|same->0,first->f(3)->g(3),second->h(3):>k(3)|>");
    check("Normal(With({x=4}, <|\"Rule\" :> (f(x) :> g(x))|>))", //
        "{Rule:>f(4):>g(4)}");
    check("With({x=5}, <|\"outer\" -> <|\"Rule\" -> (f(x)->g(x))|>|>)", //
        "<|outer-><|Rule->f(5)->g(5)|>|>");
    check("With({h=f}, assocFactory(h(d_)) := <|\"Rule\" -> (h(d)->g(d))|>); "
        + "assocFactory(f(42))[\"Rule\"]", //
        "f(42)->g(42)");
    check("With({x=6}, <|\"value\" -> x, \"unchanged\" -> y|>)", //
        "<|value->6,unchanged->y|>");
    check("With({x=7}, {f(x)->g(x), x})", "{f(7)->g(7),7}");
  }

  /** joining, transposing and sorting associations. */
  @Test
  public void testAssociationJoinSortWMA() {
    check("l1 = {<|\"id\" -> 1, \"x\" -> a|>, <|\"id\" -> 2, \"x\" -> b|>};" //
        + "l2 = {<|\"id\" -> 1, \"y\" -> c|>, <|\"id\" -> 3, \"y\" -> d|>};" //
        + "JoinAcross(l1, l2, \"id\")", //
        "{<|id->1,x->a,y->c|>}");
    check("JoinAcross(l1, l2, \"id\", \"Left\")", //
        "{<|id->1,x->a,y->c|>,<|id->2,x->b,y->Missing(Unmatched)|>}");
    check("JoinAcross(l1, l2, \"id\", \"Right\")", //
        "{<|id->1,x->a,y->c|>,<|id->3,x->Missing(Unmatched),y->d|>}");
    check("JoinAcross(l1, l2, \"id\", \"Outer\")", //
        "{<|id->1,x->a,y->c|>,<|id->2,x->b,y->Missing(Unmatched)|>,<|id->3,x->Missing(Unmatched),y->d|>}");
    check("JoinAcross(l1, l2, Key(\"id\") -> Key(\"id\"))", //
        "{<|id->1,x->a,y->c|>}");
    // a key of both keeps the value of the first list
    check("JoinAcross({<|\"id\" -> 1, \"v\" -> 1|>}, {<|\"id\" -> 1, \"v\" -> 2|>}, \"id\")", //
        "{<|id->1,v->1|>}");
    check("JoinAcross({<|\"id\" -> 1, \"v\" -> 1|>}, {<|\"id\" -> 1, \"v\" -> 2|>}, \"id\", " //
        + "KeyCollisionFunction -> Function(k, {k <> \"1\", k <> \"2\"}))", //
        "{<|id->1,v1->1,v2->2|>}");

    check("Transpose(<|a -> <|x -> 1, y -> 2|>, b -> <|x -> 3, y -> 4|>|>)", //
        "<|x-><|a->1,b->3|>,y-><|a->2,b->4|>|>");
    // the inner keys have to agree in order (an unevaluated Transpose prints as a postfix glyph)
    check("Head(Transpose(<|a -> <|x -> 1, y -> 2|>, b -> <|y -> 4, x -> 3|>|>))", //
        "Transpose");
    check("Head(Transpose(<|a -> <|x -> 1|>, b -> <|y -> 4|>|>))", //
        "Transpose");
    check("Transpose({<|x -> 1, y -> 2|>, <|x -> 3, y -> 4|>})", //
        "{<|x->1,y->2|>,<|x->3,y->4|>}");

    // ties keep their order
    check("SortBy(<|\"a\" -> {1, 2}, \"b\" -> {0, 5}, \"c\" -> {1, 1}|>, First, Greater)", //
        "<|a->{1,2},c->{1,1},b->{0,5}|>");
    check("Ordering(<|\"a\" -> 2, \"b\" -> 2, \"c\" -> 1|>, All, Greater)", //
        "{2,1,3}");
    check("Ordering(<|\"a\" -> 2, \"b\" -> 3, \"c\" -> 1|>, 2)", //
        "{3,1}");
    check(
        "{ReverseSortBy({1, -3, 2}, Abs), ReverseSortBy({{1, \"b\"}, {1, \"a\"}, {0, \"c\"}}, First), " //
            + "ReverseSortBy(<|a -> 2, b -> -3, c -> 1|>, Abs)}", //
        "{{-3,2,1},{{1,b},{1,a},{0,c}},<|b->-3,a->2,c->1|>}");

    // an association stands for its values
    check("{SubsetQ(<|a -> 1, b -> 2|>, <|a -> 1|>), SubsetQ(<|a -> 1, b -> 2|>, <|a -> 2|>), " //
        + "SubsetQ(<|a -> 1, b -> 2|>, {1}), SubsetQ({1, 2}, <|a -> 1|>)}", //
        "{True,True,True,True}");
    check(
        "{CountDistinctBy({1, 2, 3, 4}, EvenQ), CountDistinctBy(<|a -> 1, b -> 2, c -> 3|>, OddQ), " //
            + "CountDistinctBy(EvenQ)[{1, 2, 3}]}", //
        "{2,2,2}");
    check("{Discard({1, 2, 3, 4}, EvenQ), Discard(<|a -> 1, b -> 2|>, EvenQ), " //
        + "Discard({1, 2, 3, 4}, EvenQ, 1), Discard(EvenQ)[{1, 2}]}", //
        "{{1,3},<|a->1|>,{1,3,4},{1}}");

    check("xx = 5; ApplyTo(xx, f); xx", //
        "f(5)");
    check("yy = {1, 2}; yy //= Reverse; yy", //
        "{2,1}");
    check("ApplyTo(zz, f)", //
        "zz//=f");
    check("{AssociationComap({f, g}, x), AssociationComap({f, g})[x]}", //
        "{<|f->f(x),g->g(x)|>,<|f->f(x),g->g(x)|>}");
    check("AssociationComap(<|\"a\" -> f, \"b\" -> g|>, x)", //
        "AssociationComap(<|a->f,b->g|>,x)");
  }

  @Test
  public void testAssociationWMA() {
    // the values are combined by position, so the keys have to agree in order
    check("<|a -> 1, b -> 2|> + <|b -> 10, a -> 20|>", //
        "<|a->1,b->2|>+<|b->10,a->20|>");
    check("<|a -> 1, b -> 2|> + <|a -> 10, c -> 20|>", //
        "<|a->1,b->2|>+<|a->10,c->20|>");
    check("<|a -> 1, b -> 2|> + <|a -> 10, b -> 20|>", //
        "<|a->11,b->22|>");
    check("<|a -> 1, b -> 2|> == <|b -> 2, a -> 1|>", //
        "False");
    check("<|a -> 1, b -> 2|> == <|a -> 1, b -> 2|>", //
        "True");
    check("<|\"a\" -> 1|>[[{\"a\", \"z\"}]]", //
        "<|a->1,z->Missing(KeyAbsent,z)|>");
    check("Depth(<|a -> <|b -> 1|>|>)", //
        "3");
    check("<|a -> 1|> /. Association -> List", //
        "{a->1}");
    // ties under a strict order come out reversed
    check("Sort(<|\"a\" -> 2, \"b\" -> 2, \"c\" -> 1, \"d\" -> 2|>, Greater)", //
        "<|d->2,b->2,a->2,c->1|>");
    check("Sort(Range(10), Mod(#1, 3) > Mod(#2, 3) &)", //
        "{8,5,2,10,7,4,1,9,6,3}");
    check("Sort({3, 1, 2, 1}, Order)", //
        "{1,1,2,3}");
    check("SortBy({{1, \"b\"}, {1, \"a\"}}, First)", //
        "{{1,a},{1,b}}");
    // an existing key moves to the end
    check("Append(<|\"a\" -> 1, \"b\" -> 2|>, \"a\" -> 9)", //
        "<|b->2,a->9|>");
    check("KeyTake(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, {\"c\", \"a\", \"c\"})", //
        "<|a->1,c->3|>");
    check("<|a -> 1, b -> 2, a -> 3|>", //
        "<|a->3,b->2|>");
    check("KeyMemberQ(<|x -> 1, y -> 2|>, _)", //
        "True");
    check("KeyMemberQ(\"a\")[<|\"a\" -> 1|>]", //
        "True");
    check("KeyFreeQ(<|1 -> 1|>, _Integer)", //
        "False");
    check("KeySortBy(Minus)[<|1 -> 1, 2 -> 2|>]", //
        "<|2->2,1->1|>");
    check("#a &[<|\"b\" -> 3|>]", //
        "#a");
    check("<|a -> 1, Splice({b -> 2, c -> 3})|>", //
        "<|a->1,b->2,c->3|>");
  }

  @Test
  public void testThreadAssociation() {
    // the value of a RuleDelayed is held and is never re-evaluated, so Plus has to drop its
    // identity element 0 before threading: the first element is <|s1->0,s2:>1|> and not
    // <|s1->0,s2:>0+1|>
    check("{0,1,2,3}+<|s1->0,s2:>1|>", //
        "{<|s1->0,s2:>1|>,<|s1->1,s2:>1+1|>,<|s1->2,s2:>2+1|>,<|s1->3,s2:>3+1|>}");
    check("Factor({0,1,2,3}+<|s1->0,s2:>1|>)", //
        "{<|s1->0,s2:>Factor(1)|>,<|s1->1,s2:>Factor(1+1)|>,<|s1->2,s2:>Factor(2+1)|>,<|s1->\n" //
            + "3,s2:>Factor(3+1)|>}");
    check("0 + <|s2:>a|>", //
        "<|s2:>a|>");
    check("1 * <|s2:>a|>", //
        "<|s2:>a|>");
    // 0 is the absorbing element of Times, not its identity element, so it isn't dropped
    check("0 * <|s2:>a|>", //
        "<|s2:>0*a|>");
    check("1 + <|s2:>a|>", //
        "<|s2:>1+a|>");
  }

  @Test
  public void testAssociationApply() {
    check("Apply(Plus,<|\"a\" -> 2, \"b\" -> 4, \"c\" -> 6|>)", //
        "12");
  }

  @Test
  public void testAssociation001() {
    check("Head(<|a -> x, b -> y, c -> z|>)", //
        "Association");
    check("<|a -> x, b -> y|>", //
        "<|a->x,b->y|>");
    check("Association({a -> x, b -> y})", //
        "<|a->x,b->y|>");
    check("<|a -> x, b -> y, <|a -> z, d -> t|>|>", //
        "<|a->z,b->y,d->t|>");
    check("<|a -> x, b -> y, c -> <|d -> t|>|>", //
        "<|a->x,b->y,c-><|d->t|>|>");
    check("%(\"s\")", //
        "Missing(KeyAbsent,s)");
    check("<|a -> x, b + c -> y, {<|{}|>, a -> {z}}|>", //
        "<|a->{z},b+c->y|>");
    check("%(a)", //
        "{z}");
    check("<|\"x\" -> 1, {y} -> 1|>", //
        "<|x->1,{y}->1|>");
    check(" %(\"x\")", //
        "1");
  }

  @Test
  public void testAssociateTo() {
    check("aa=42", //
        "42");
    // AssociateTo: aa is not a variable with a value, so its value cannot be changed.
    check("AssociateTo(aa , c->17)", //
        "AssociateTo(aa,c->17)");

    check("assoc = <|\"A\" -> <|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>|>", //
        "<|A-><|a->1,b->2,c->3|>|>");
    // for (int i = 0; i < 300000; i++) {
    // check(
    // "AssociateTo(assoc, \"" + i + "\" -> 11);", //
    // "");
    // }
    check("AssociateTo(assoc, \"A\" -> 11)", //
        "<|A->11|>");
    check("assoc", //
        "<|A->11|>");

    check("assoc = Association({a -> 1, b -> 2, c -> 3})", //
        "<|a->1,b->2,c->3|>");
    check("AssociateTo(assoc, a -> 11)", //
        "<|a->11,b->2,c->3|>");
    check("AssociateTo(assoc, d -> 4)", //
        "<|a->11,b->2,c->3,d->4|>");
    check("assoc", //
        "<|a->11,b->2,c->3,d->4|>");

    check("assoc = Association({a -> 1, b -> 2})", //
        "<|a->1,b->2|>");
    check("assoc2 = <|c -> 3|>", //
        "<|c->3|>");
    check("AssociateTo(assoc, assoc2)", //
        "<|a->1,b->2,c->3|>");
    check("AppendTo(assoc, assoc2)", //
        "<|a->1,b->2,c->3|>");
    check("assoc", //
        "<|a->1,b->2,c->3|>");
    check("assoc2", //
        "<|c->3|>");

    check("a = {Association({a -> 1, b -> 2}), Association({c -> 3, d -> 4})}", //
        "{<|a->1,b->2|>,<|c->3,d->4|>}");
    check("AssociateTo(a[[2]], c->17)", //
        "{<|a->1,b->2|>,<|c->17,d->4|>}");
    check("a", //
        "{<|a->1,b->2|>,<|c->17,d->4|>}");
  }

  /**
   * <code>AssociateTo</code> changes the value of one variable. A second variable which was given
   * the same association, a list which contains it and the result of an earlier call are values of
   * their own and stay as they are. The association used to be changed in place whoever else had
   * it.
   */
  @Test
  public void testAssociateToChangesOneVariable() {
    // the variable which was copied from
    check("p = <|1->2|>; q = p; AssociateTo(p, 3->4); {p, q}", //
        "{<|1->2,3->4|>,<|1->2|>}");
    // the variable which was copied to
    check("p = <|1->2|>; q = p; AssociateTo(q, 3->4); {p, q}", //
        "{<|1->2|>,<|1->2,3->4|>}");
    // both, one after the other
    check("p = <|1->2|>; AssociateTo(p, 3->4); q = p; AssociateTo(p, 5->6); "
        + "AssociateTo(q, 7->8); {p, q}", //
        "{<|1->2,3->4,5->6|>,<|1->2,3->4,7->8|>}");
    // inside another expression
    check("p = <|1->2|>; l = {p, p}; AssociateTo(p, 3->4); {p, l}", //
        "{<|1->2,3->4|>,{<|1->2|>,<|1->2|>}}");
    check("p = <|1->2|>; q = <|\"k\"->p|>; AssociateTo(p, 3->4); {p, q}", //
        "{<|1->2,3->4|>,<|k-><|1->2|>|>}");
    // through a function
    check("p = <|1->2|>; idf(x_) := x; q = idf(p); AssociateTo(p, 3->4); {p, q}", //
        "{<|1->2,3->4|>,<|1->2|>}");
    // a value which Block puts back
    check("p = <|1->2|>; q = p; Block({p = <|9->9|>}, AssociateTo(p, 8->8)); "
        + "AssociateTo(p, 3->4); {p, q}", //
        "{<|1->2,3->4|>,<|1->2|>}");
  }

  /**
   * Two things can be wrong with a call, and each has its message: the variable does not hold an
   * association (<code>invak</code>), or what should be added is no rule (<code>invdt</code>).
   * The two texts stood under each other's name.
   */
  @Test
  public void testAssociateToSaysWhatIsWrong() {
    String messages = messages("p = 5; AssociateTo(p, 1->2)");
    assertTrue(messages.contains("The argument 5 is not a valid Association."), messages);

    messages = messages("p = <|1->2|>; AssociateTo(p, 3)");
    assertTrue(messages.contains("The argument is not a rule or a list of rules."), messages);

    messages = messages("p = {5, 6}; AssociateTo(p[[1]], 1->2)");
    assertTrue(messages.contains("The argument 5 is not a valid Association."), messages);

    // the other functions which use the second message
    for (String input : new String[] {"p = <|1->2|>; AppendTo(p, 3)",
        "p = <|1->2|>; PrependTo(p, 3)", "Append(<|1->2|>, 3)", "Prepend(<|1->2|>, 3)"}) {
      messages = messages(input);
      assertTrue(messages.contains("The argument is not a rule or a list of rules."),
          input + ": " + messages);
    }
  }

  /**
   * "Not a variable with a value" is the message for a symbol which has no value. It used to be
   * printed as well whenever one of these functions could not work with the value a variable does
   * have, after the message which says what is wrong with it.
   */
  @Test
  public void testNoValueMessageOnlyWithoutAValue() {
    final String noValue = "is not a variable with a value";
    for (String input : new String[] {"p = 5; AssociateTo(p, 1->2)",
        "p = <|1->2|>; AssociateTo(p, 3)", "p = <|1->2|>; AppendTo(p, 3)",
        "p = <|1->2|>; PrependTo(p, 3)", "p = 5; AppendTo(p, 1)", "p = \"abc\"; PrependTo(p, 1)"}) {
      String messages = messages(input);
      assertTrue(!messages.contains(noValue), input + ": " + messages);
      // exactly one message, the one about the value
      assertEquals(1, messages.strip().split("\n").length, input + ": " + messages);
    }
    // a value which is no list and no association
    assertTrue(messages("p = 5; AppendTo(p, 1)")
        .contains("Nonatomic expression expected at position 1 in AppendTo(p,1)."));
    assertTrue(messages("p = 5; PrependTo(p, 1)")
        .contains("Nonatomic expression expected at position 1 in PrependTo(p,1)."));
    check("p = 5; AppendTo(p, 1)", //
        "AppendTo(p,1)");
    check("p", //
        "5");

    // and a symbol without a value still says so
    for (String input : new String[] {"ClearAll(nv); AssociateTo(nv, 1->2)",
        "ClearAll(nv); AppendTo(nv, 1)", "ClearAll(nv); PrependTo(nv, 1)"}) {
      String messages = messages(input);
      assertTrue(messages.contains("nv " + noValue), input + ": " + messages);
    }
  }

  /** Evaluate <code>input</code> and return what was printed as messages. */
  private String messages(String input) {
    EvalEngine engine = evaluator.getEvalEngine();
    PrintStream previous = engine.getErrorPrintStream();
    StringWriter errorWriter = new StringWriter();
    PrintStream errors = new PrintStream(new WriterOutputStream(errorWriter));
    engine.setErrorPrintStream(errors);
    try {
      evaluator.eval(input);
    } finally {
      errors.flush();
      engine.setErrorPrintStream(previous);
    }
    return errorWriter.toString();
  }

  /** What <code>AssociateTo</code> returns is the value at that moment. */
  @Test
  public void testAssociateToResultIsAValue() {
    check("p = <|1->2|>; r = AssociateTo(p, 3->4); AssociateTo(p, 5->6); {p, r}", //
        "{<|1->2,3->4,5->6|>,<|1->2,3->4|>}");
    check("p = <||>; Table(AssociateTo(p, i->i), {i, 3})", //
        "{<|1->1|>,<|1->1,2->2|>,<|1->1,2->2,3->3|>}");
    // the returned copy answers for its keys like any association
    check("p = <|1->2|>; r = AssociateTo(p, 3->4); "
        + "{r[3], Keys(r), KeyExistsQ(r, 1), KeyExistsQ(r, 5), KeyDrop(r, 1), r}", //
        "{4,{1,3},True,False,<|3->4|>,<|1->2,3->4|>}");
    // a loop still collects everything, and a key which is there already is replaced
    check("p = <|\"x\"->1|>; Do(AssociateTo(p, i->i^2), {i, 4}); AssociateTo(p, 2->0); p", //
        "<|x->1,1->1,2->0,3->9,4->16|>");
    check("p = <|\"x\"->1|>; sq(k_) := AssociateTo(p, k->k^2); sq(2); sq(3); p", //
        "<|x->1,2->4,3->9|>");
  }

  /** The same for the other two functions which extend the association of a variable. */
  @Test
  public void testAppendToAndPrependToChangeOneVariable() {
    check("p = <|1->2|>; q = p; AppendTo(p, 3->4); {p, q}", //
        "{<|1->2,3->4|>,<|1->2|>}");
    check("p = <|1->2|>; q = p; PrependTo(p, 3->4); {p, q}", //
        "{<|3->4,1->2|>,<|1->2|>}");
    check("p = <|1->2|>; q = p; PrependTo(q, 3->4); AppendTo(q, 5->6); {p, q}", //
        "{<|1->2|>,<|3->4,1->2,5->6|>}");
    check("p = <|1->2|>; r = AppendTo(p, 3->4); PrependTo(p, 0->0); {p, r}", //
        "{<|0->0,1->2,3->4|>,<|1->2,3->4|>}");
    // these already kept the other variable
    check("p = <|1->2, 3->4|>; q = p; KeyDropFrom(p, 1); {p, q}", //
        "{<|3->4|>,<|1->2,3->4|>}");
    check("p = <|1->2|>; q = p; p[7] = 8; {p, q}", //
        "{<|1->2,7->8|>,<|1->2|>}");
    check("l = {1,2}; m = l; AppendTo(l, 3); PrependTo(m, 0); {l, m}", //
        "{{1,2,3},{0,1,2}}");
  }

  /**
   * A copy of an association builds its key index when a key is first asked for. Whatever is done
   * to the copy or to the original before that, both must answer for their own keys.
   */
  @Test
  public void testCopyBuildsItsOwnKeyIndex() {
    IAssociation original = F.assoc(F.List(F.Rule(F.C1, F.C2), F.Rule(F.C3, F.C4)));
    IAssociation copy = original.copy();
    original.appendRule(F.Rule(F.C5, F.C6));
    assertEquals("<|1->2,3->4|>", copy.toString());
    assertEquals(0, copy.getRulePosition(F.C5));
    assertEquals(2, copy.getRulePosition(F.C3));
    assertEquals(3, original.getRulePosition(F.C5));

    // removing from a copy which has no index yet: the positions behind move up by one
    IAssociation removed = original.copy();
    removed.remove(1);
    assertEquals("<|3->4,5->6|>", removed.toString());
    assertEquals(0, removed.getRulePosition(F.C1));
    assertEquals(1, removed.getRulePosition(F.C3));
    assertEquals(2, removed.getRulePosition(F.C5));

    // putting a rule in front of one
    IAssociation prepended = original.copy();
    prepended.prependRule(F.Rule(F.C7, F.C8));
    assertEquals("<|7->8,1->2,3->4,5->6|>", prepended.toString());
    assertEquals(1, prepended.getRulePosition(F.C7));
    assertEquals(4, prepended.getRulePosition(F.C5));
    assertEquals("<|1->2,3->4,5->6|>", original.toString());
  }

  @Test
  public void testAssociation() {
    check(" <|{}|>", //
        "<||>");
    check("PossibleZeroQ(RegularExpression(<|a->0,b:>1|>))", //
        "False");
    check("pinfo = <|\"firstName\" -> \"John\", \"lastName\" -> \"Doe\"|>", //
        "<|firstName->John,lastName->Doe|>");
    check("pinfo[[\"lastName\"]]", //
        "Doe");
    check("pinfo[[{\"lastName\"}]]", //
        "<|lastName->Doe|>");
    check("pinfo[[{\"firstName\", \"lastName\"}]]", //
        "<|firstName->John,lastName->Doe|>");
    check("AppendTo(pinfo, \"lastName\" -> \"Wayne\")", //
        "<|firstName->John,lastName->Wayne|>");

    check("<|\"a\" -> b, \"c\" -> d|>[\"c\"]", //
        "d");

    check("<|\"a\" -> b, \"c\" -> d|>[[\"c\"]]", //
        "d");

    check("<|a -> x, b -> y, <|a -> z, d -> t|>|>", //
        "<|a->z,b->y,d->t|>");
    check("<|a -> x, b -> y, <|a -> z, d -> t|>|>[\"s\"]", //
        "Missing(KeyAbsent,s)");
    check("<|a -> x, b + c -> y, {<|{}|>, a -> {z}}|>", //
        "<|a->{z},b+c->y|>");
    check("<|<|a -> v|> -> x, <|b -> y, a -> <|c -> z|>, {}, <||>|>, {d}|>[c]", //
        "Association(<|a->v|>->x,<|b->y,a-><|c->z|>|>,{d})[c]");

    check("assoc = <|a -> x, \"b\" -> y, c -> z|>", //
        "<|a->x,b->y,c->z|>");
    check("assoc[\"b\"] = w", //
        "w");
    check("assoc", //
        "<|a->x,b->w,c->z|>");

    check("Association()", //
        "<||>");
    check("Association(a->x)", //
        "<|a->x|>");
    check(
        "Association({f->g,h->o},<|A->1,B->2,C->3,D->4|>,<|a->1,b->2,c->3,d->4,e->5|>,<|U->1,V->2|>)", //
        "<|f->g,h->o,A->1,B->2,C->3,D->4,a->1,b->2,c->3,d->4,e->5,U->1,V->2|>");
    // TODO
    // check("f(<|1 -> 2, 3 -> 4|>) /. f(<|a_ -> b_, ___|>) -> f(a, b)", //
    // "");
    check("<|a -> 6, b -> 2, c -> 3|> +x+2*y+z^3", //
        "<|a->6+x+2*y+z^3,b->2+x+2*y+z^3,c->3+x+2*y+z^3|>");
    check("Sin(<|a -> 6, b -> 2, c -> 3|>)", //
        "<|a->Sin(6),b->Sin(2),c->Sin(3)|>");

    check("f[#u, #v, #u] &[<|\"u\" -> x, \"v\" -> y|>]", //
        "f(x,y,x)");
    check("#y &[<|\"x\" -> 1, \"y\" -> 2|>, <|\"x\" -> 3, \"y\" -> 4|>]", //
        "2");
    check("#2[\"y\"] &[<|\"x\" -> 1, \"y\" -> 2|>, <|\"x\" -> 3, \"y\" -> 4|>]", //
        "4");
    check("#2 &[<|\"x\" -> 1, \"y\" -> 2|>, <|\"x\" -> 3, \"y\" -> 4|>]", //
        "<|x->3,y->4|>");

    check("Extract(<|a -> 1, b -> 2|>, {{Key(a)}, {Key(b)}})", //
        "{1,2}");
    check("{<|\"a\" -> x, \"b\" -> z|>}[[1, \"b\"]]", //
        "z");
    check("{<|a -> x, b -> {y, z}|>, w}[[1, Key(b), 2]]", //
        "z");
    check("<|a -> b, c -> d|>[[Key(a)]]", //
        "b");
    check("<|\"a\" -> b, \"c\" -> d|>[[\"c\"]]", //
        "d");
    check("<|a -> b, c -> d|>[k]", //
        "Missing(KeyAbsent,k)");

    check("KeySort(<|2 -> y, 3 -> z, 1 -> x|>)", //
        "<|1->x,2->y,3->z|>");
    check("KeySort(<|2 -> y, 3 -> z, 1 -> x|>, Greater)", //
        "<|3->z,2->y,1->x|>");

    check("Counts({1,2,3,4,5,6,7,8,9,7,5,4,5,6,7,3,2,1,3,4,5,2,2,2,3,3,3,3,3})", //
        "<|1->2,2->5,3->8,4->3,5->4,6->2,7->3,8->1,9->1|>");
    check("Counts({a,b,c,a})", //
        "<|a->2,b->1,c->1|>");
    // the keys are in the order of their first occurrence
    check("Counts({7,3,7,11,3,1,7})", //
        "<|7->3,3->2,11->1,1->1|>");
    check("Counts({\"q\",x,\"q\",2})", //
        "<|q->2,x->1,2->1|>");
    // check("Counts(RandomInteger({0, 1}, 100))", //
    // "<|0->55,1->45|>");

    //
    check("ref = <|a -> x, b -> y, c -> z|>", //
        "<|a->x,b->y,c->z|>");
    check("ref[b]=w", //
        "w");
    check("ref", //
        "<|a->x,b->w,c->z|>");
    check("<|a :> (Print(z); 1), b :> (Print(y); 2), c :> (Print(z); 3)|>", //
        "<|a:>(Print(z);1),b:>(Print(y);2),c:>(Print(z);3)|>");
    check("<|a :> (Print(z); 1), b :> (Print(y); 2), c :> (Print(z); 3)|>[b]", //
        "2");
    check("Select(<|a -> 4, b -> 2, c -> 1, d -> 5|>, # > 3 &)", //
        "<|a->4,d->5|>");

    check(" <|a :> 1 + 1, b -> Nothing|> ", //
        "<|a:>1+1,b->Nothing|>");
    check("<|a->b, b->x,{}, a->d, b->y, a->e, {}|>", //
        "<|a->e,b->y|>");
    check("Total( <|a -> 4, b -> 2, c -> 1, d -> 5|> )", //
        "12");

    check("Map(f, <|a -> 4, b -> 2, c -> 1, d -> 5|>)", //
        "<|a->f(4),b->f(2),c->f(1),d->f(5)|>");
    check("Association({ahey->avalue, bkey->bvalue, ckey->cvalue})", //
        "<|ahey->avalue,bkey->bvalue,ckey->cvalue|>");
    check("<|a->x, b->y, c->z|>[b]", //
        "y");
    check("<|a->x, b->y, c->z|>", //
        "<|a->x,b->y,c->z|>");
    check("Normal(<|a->x, b->y, c->z|>)", //
        "{a->x,b->y,c->z}");

    check("<|a->x, b->y, c->z|> // FullForm", //
        "Association(Rule(a, x), Rule(b, y), Rule(c, z))");
    check("Level(<|a -> x, b -> y|>, {1})", //
        "{x,y}");
    check("Depth(<|a -> x, b -> y|>)", //
        "2");
    check("Count(<|1 -> 1 + x^2, 2 -> x^4, 3 -> a + (1 + x^2)^2|>, x^_, Infinity)", //
        "3");

    // Fall back if no rules were parsed
    check("<|a, b|>", //
        "Association(a,b)");
    check("<|a -> 6, b -> 2, c -> 3|> + 500", //
        "<|a->506,b->502,c->503|>");
    check(
        "f(#[\"apples\"], #[\"oranges\"]) &[<|\"apples\" -> 10, \"oranges\" -> 12, \"pears\" -> 4|>]", //
        "f(10,12)");
    check("f(#apples, #oranges) &[<|\"apples\" -> 10, \"oranges\" -> 12, \"pears\" -> 4|>] ", //
        "f(10,12)");
  }

  /**
   * <code>MissingBehavior</code> is an option of <code>Query</code>: under the default
   * <code>Automatic</code> a statistical operator ignores what is not there, and under
   * <code>None</code> it sees the level as it stands.
   */
  @Test
  public void testQueryMissingBehavior() {
    // "Missing elements are dropped or ignored in aggregation functions"
    check("Query(Total)[{1, 2, 3, Missing()}]", //
        "6");
    check("Query(Mean)[{1, 2, 3, Missing()}]", //
        "2");
    check("Query(Total)[<|\"a\" -> 1, \"b\" -> Missing()|>]", //
        "1");
    // one level down, per element
    check("Query(All, Total)[{{1, Missing()}, {2, 3}}]", //
        "{1,5}");

    // "Empty lists yield Missing[Indeterminate]" - and a level with nothing left is empty
    check("Query(Total)[{Missing(), Missing()}]", //
        "Missing(Indeterminate)");
    check("Query(Mean)[{}]", //
        "Missing(Indeterminate)");

    // None asks for the ordinary behaviour
    check("Query(Total, MissingBehavior -> None)[{1, 2, 3, Missing()}]", //
        "6+Missing()");

    // only the statistical operators ignore it. Length counts what is there, missing or not
    check("Query(Length)[{1, 2, Missing()}]", //
        "3");

    // and a query with nothing missing is what it always was
    check("Query(Total)[{1, 2, 3}]", //
        "6");
    check("Query(1)[{10, 20}]", //
        "10");
    check("Query(Select(Function(# > 1)))[{1, 2, 3}]", //
        "{2,3}");
  }

  /**
   * Associations order by their rules. They used to order by nothing at all: the inherited
   * comparison reaches its element by element branch only for something that answers
   * <code>True</code> to <code>AtomQ</code>'s opposite - and an association reports itself as not
   * an <code>AST</code> - so every pair fell through to comparing hierarchies, which is the same
   * number for all of them. Everything that orders canonically then saw every association as equal
   * to every other.
   */
  @Test
  public void testAssociationOrder() {
    check("Order(<|a->1|>, <|a->2|>)", //
        "1");
    check("Order(<|a->2|>, <|a->1|>)", //
        "-1");
    check("Order(<|a->1|>, <|a->1|>)", //
        "0");
    // the key orders before the value
    check("Order(<|a->2|>, <|b->1|>)", //
        "1");
    // fewer rules orders first
    check("Order(<|a->1|>, <|a->1,b->2|>)", //
        "1");

    // Union dedupes by that order, so it used to keep one row out of any number
    check("Union({<|a->1|>, <|a->2|>, <|a->3|>})", //
        "{<|a->1|>,<|a->2|>,<|a->3|>}");
    check("Union({<|a->1|>, <|a->1|>})", //
        "{<|a->1|>}");
    check("Union({<|a->1|>}, {<|a->2|>})", //
        "{<|a->1|>,<|a->2|>}");
    check(
        "Length(Union({<|\"a\"->1,\"b\"->\"x\"|>, <|\"a\"->2,\"b\"->\"y\"|>,"
            + "<|\"a\"->3,\"b\"->\"x\"|>}))", //
        "3");

    // ... and Sort left them where they lay
    check("Sort({<|a->3|>, <|a->1|>, <|a->2|>})", //
        "{<|a->1|>,<|a->2|>,<|a->3|>}");
    check("Sort({<|b->1|>, <|a->2|>})", //
        "{<|a->2|>,<|b->1|>}");

    // DeleteDuplicates compares with SameQ and was right all along
    check("DeleteDuplicates({<|a->1|>, <|a->2|>})", //
        "{<|a->1|>,<|a->2|>}");

    // an association against something that is not one goes through the inherited comparison,
    // which orders by the heads: Association before f
    check("Order(<|a->1|>, f(1))", //
        "1");
  }

  @Test
  public void testAssociationMap() {
    check("AssociationMap(Reverse,<|a->1,b->2|>)", //
        "<|1->a,2->b|>");
    check("AssociationMap(f,<|x->10,y->20|>)", //
        "Association(f(x->10),f(y->20))");
    check("AssociationMap(StringLength,{\"cat\",\"horse\",\"ox\"})", //
        "<|cat->3,horse->5,ox->2|>");
    check("AssociationMap(f)[{1,2,3}]", //
        "<|1->f(1),2->f(2),3->f(3)|>");
    check("AssociationMap(f)", //
        "AssociationMap(f)");

    check("i = 0;AssociationMap({#, i++} &, {a, b, b})", //
        "<|a->{a,0},b->{b,2}|>");
    check("AssociationMap(Reverse,<|U->1,V->2|>)", //
        "<|1->U,2->V|>");
    check("AssociationMap(f,{U,V})", //
        "<|U->f(U),V->f(V)|>");

    check("AssociationMap(f, {a, b, c, d})", //
        "<|a->f(a),b->f(b),c->f(c),d->f(d)|>");
    check("AssociationMap(Reverse, <|a -> 1, b -> 2, c -> 3, d -> 4|>)", //
        "<|1->a,2->b,3->c,4->d|>");

    check("AssociationMap(f) @ {a, b, c, d}", //
        "<|a->f(a),b->f(b),c->f(c),d->f(d)|>");
    check("AssociationMap[Length, <|a -> 1, b -> 2|>]", //
        "Association(2,2)");
  }

  @Test
  public void testAssociationQ() {
    check("AssociationQ(<|a, b|>)", //
        "False");
    check("AssociationQ(<|a->x, b->y, c->z|>)", //
        "True");
    check("AssociationQ(<|a, b|>)", //
        "False");
    check("AssociationQ(<|ahey->avalue, bkey->bvalue, ckey->cvalue|>)", //
        "True");
  }

  @Test
  public void testAssociationThread() {
    check("AssociationThread({1, 2, 1} :> {\"eins\", \"two\", \"one\"})", //
        "<|1:>one,2:>two|>");
    check("AssociationThread({1, 2, 1} -> {\"eins\", \"two\", \"one\"})", //
        "<|1->one,2->two|>");

    check("AssociationThread({\"U\",\"V\"},{1,2})", //
        "<|U->1,V->2|>");
    check("AssociationThread({U,V}->{1,2})", //
        "<|U->1,V->2|>");
    check("AssociationThread({U,V}:>{1,2})", //
        "<|U:>1,V:>2|>");
  }

  @Test
  public void testKey() {
    check("<|1 -> a, 3 -> b|>[[Key(3)]]", //
        "b");
    check("<|a -> b, c -> d|>[Key(a)]", //
        "Missing(KeyAbsent,Key(a))");
    check("Key(z)[<|a -> b, c -> d|>]", //
        "Missing(KeyAbsent,z)");
    check("Key(a)[<|a -> b, c -> d|>]", //
        "b");

    check("<|\"a\" -> b, \"c\" -> d|>[[\"c\"]]", //
        "d");
  }

  @Test
  public void testKeys01() {
    check("a = <|k1 -> 1, k2 -> 2, {k1, k2} -> 3, Key(k2) -> 4|>", //
        "<|k1->1,k2->2,{k1,k2}->3,Key(k2)->4|>");
    check("Lookup(a ,k1)", //
        "1");
    check("Lookup(a ,Key(k1))", //
        "1");
    check("Lookup(a ,{Key(k1), Key(k2)})", //
        "{1,2}");
    check("Lookup(a ,Key({k1, k2}))", //
        "3");
    check("Lookup(a ,Key(k2))", //
        "2");
    check("Lookup(a ,Key(Key(k2)))", //
        "4");
  }

  @Test
  public void testKeys02() {
    check("Keys(<|a -> x, a -> y, <|a -> z, <|b -> t|>, <||>, {}|>|>)", //
        "{a,b}");
    check("Keys(<|a -> x, b -> y|>)", //
        "{a,b}");
    check("Keys({a -> x, b -> y})", //
        "{a,b}");
    check("Keys({<|a -> x, b -> y|>, {w -> z, {}}})", //
        "{{a,b},{w,{}}}");
    check("Keys({c -> z, b -> y, a -> x})", //
        "{c,b,a}");
    check("Keys(a:>x)", //
        "a");
    check("Keys({a -> x, a -> y, {a -> z, <|b -> t|>, <||>, {}}})", //
        "{a,a,{a,{b},{},{}}}");
    check("Keys({a -> x, a -> y, <|a -> z, {b -> t}, <||>, {}|>})", //
        "{a,a,{a,b}}");
    check("Keys(<|a -> x, a -> y, <|a -> z, <|b -> t|>, <||>, {}|>|>)", //
        "{a,b}");
    check("Keys(<|a -> x, a -> y, {a -> z, {b -> t}, <||>, {}}|>)", //
        "{a,b}");
    /*
     * #> Keys[<|a -> x, a -> y, {a -> z, {b -> t}, <||>, {}}|>] = {a, b} #> Keys[<|a -> x, <|a ->
     * y, b|>|>] : The argument Association[a -> x, Association[a -> y, b]] is not a valid
     * Association or a list of rules. = Keys[Association[a -> x, Association[a -> y, b]]] #>
     * Keys[<|a -> x, {a -> y, b}|>] : The argument Association[a -> x, {a -> y, b}] is not a valid
     * Association or a list of rules. = Keys[Association[a -> x, {a -> y, b}]] #> Keys[{a -> x, <|a
     * -> y, b|>}] : The argument Association[a -> y, b] is not a valid Association or a list of
     * rules. = Keys[{a -> x, Association[a -> y, b]}] #> Keys[{a -> x, {a -> y, b}}] : The argument
     * b is not a valid Association or a list of rules. = Keys[{a -> x, {a -> y, b}}]
     */
    // check("Keys({a -> x, {a -> y, b}})", //
    // "");
    check("Keys(a -> x, b -> y)", //
        "(b->y)[a]");

    check("Keys(<|k->v|>)", //
        "{k}");
    check("Keys(k:>v,f)", //
        "f(k)");
    check("Keys(<|ahey->avalue, bkey->bvalue, ckey->cvalue|>)", //
        "{ahey,bkey,ckey}");
    check("Keys( <|a -> 2, Nothing -> 2|>, Hold )", //
        "{Hold(a),Hold(Nothing)}");
    check("Keys( <|a -> 4, b -> 2, c -> 1, d -> 5|> )", //
        "{a,b,c,d}");
    check("Keys({ahey->avalue, bkey->bvalue, ckey->cvalue})", //
        "{ahey,bkey,ckey}");
    check("Keys({<|a -> 1, b -> 2|>, {w -> 3, {}}})", //
        "{{a,b},{w,{}}}");
    check("Keys({<|a -> x, b -> y|>, <|a -> <|1 -> i, 2 -> j|>, b -> y|>})", //
        "{{a,b},{a,b}}");
  }

  @Test
  public void testKeySelect() {

    check("r = {beta -> 4, alpha -> 2, x -> 4, z -> 2, w -> 0.8};", //
        "");
    check("KeySelect(r, MatchQ(#,alpha|x)&)", //
        "<|Alpha->2,x->4|>");
    check("KeySelect(<|1 -> a, 2 -> b, 3 -> c|>, OddQ)", //
        "<|1->a,3->c|>");
    check("KeySelect(<|1 -> a, 2 -> b, 3 -> c|>, <|1 -> False, 2 -> True,  3 -> True|>)", //
        "<|2->b,3->c|>");
    check("KeySelect(OddQ)[<|1 -> 2, 2 -> 3, 3 -> 4|>]", //
        "<|1->2,3->4|>");
  }

  @Test
  public void testKeySort() {
    check("KeySort(<|c -> 1, b -> 2, a -> 4|>)", //
        "<|a->4,b->2,c->1|>");
  }

  @Test
  public void testGroupBy() {

    check("GroupBy({7},{})", //
        "{7}");
    check("assoc=<|key1->2, key2->4, key3->4, key4->2, key5->7, key6->4|>", //
        "<|key1->2,key2->4,key3->4,key4->2,key5->7,key6->4|>");
    check("GroupBy(assoc, Identity, Keys)", //
        "<|2->{key1,key4},4->{key2,key3,key6},7->{key5}|>");

    check("expr = {{a}, {a, b}, {a, c}, {a, b, c, d}, {a, b, c, f}, {b, c}, {b, d}};", //
        "");
    check(
        "hg = Normal @ GroupBy(# /. {} -> Nothing , First -> Rest,  Function(x, hg(x, #2))) /. {Rule(a_, {b_}) :> Rule(a, b), Rule(a_, {}) :> #2(a)} &;", //
        "");
    check("hg(expr, func)", //
        "{a->{b->c->{func(d),func(f)},func(c)},b->{func(c),func(d)}}");

    check("GroupBy({{a, b}, {a, c}, {b, c}}, First)", //
        "<|a->{{a,b},{a,c}},b->{{b,c}}|>");
    check("GroupBy({{a, x}, {b, v}, {a, y}, {a, z}, {b, w}}, First -> Last, Mean)", //
        "<|a->1/3*(x+y+z),b->1/2*(v+w)|>");
    check("GroupBy(Range(10), {PrimeQ, OddQ})", //
        "<|False-><|False->{4,6,8,10},True->{1,9}|>,True-><|False->{2},True->{3,5,7}|>|>");
    check("GroupBy(<|a -> 1, b -> 2, c -> 4|>, {EvenQ, PrimeQ})", //
        "<|False-><|False-><|a->1|>|>,True-><|False-><|c->4|>,True-><|b->2|>|>|>");
    check("GroupBy({{{a}, b}, {{a}, d}}, Extract({1, 1}))", //
        "<|a->{{{a},b},{{a},d}}|>");
    check("GroupBy({{{a}, b}, {{a}, d}}, Extract(2) ->Extract({1, 1}))", //
        "<|b->{a},d->{a}|>");
    check("GroupBy({<|1 -> a, 2 -> b|>, <|1 -> a, 2 -> c|>}, First)", //
        "<|a->{<|1->a,2->b|>,<|1->a,2->c|>}|>");
    check("GroupBy({<|1 -> a, 2 -> b|>, <|2 -> a, 3 -> c|>}, Key(2))", //
        "<|a->{<|2->a,3->c|>},b->{<|1->a,2->b|>}|>");
    check("GroupBy({<|1 -> a, 2 -> c|>, <|1 -> b, 2 -> c|>}, Key(2)-> Key(1))", //
        "<|c->{a,b}|>");
    check("GroupBy({<|1 -> a, 2 -> b|>, <|1 -> a, 3 -> c|>}, Key(2))", //
        "<|b->{<|1->a,2->b|>},Missing(KeyAbsent,2)->{<|1->a,3->c|>}|>");
    check("GroupBy(Range(-4, 4), {Positive, EvenQ}, MatrixForm)", //
        "<|False-><|False->{-3,-1},True->{-4,-2,0}|>,True-><|False->{1,3},True->{2,4}|>|>");

    check("GroupBy(First) @ {{a, b}, {a, c}, {b, c}}", //
        "<|a->{{a,b},{a,c}},b->{{b,c}}|>");
    check("GroupBy(<|a -> 1, b -> 2, c -> 4|>, EvenQ -> (# + 1 &))", //
        "<|False-><|a->2|>,True-><|b->3,c->5|>|>");
  }

  @Test
  public void testKeyDrop() {
    check("KeyDrop(<|a -> 1, b -> 2|>, a)", //
        "<|b->2|>");
    check("assoc= <|a -> 1, b -> 2|>;KeyDropFrom(assoc, a)", //
        "<|b->2|>");
    check("KeyDrop(<|a -> 1, b -> 2, c -> 3, d -> 4|>, {a, d})", //
        "<|b->2,c->3|>");
    check("KeyDrop({<|a -> 1, b -> 2|>, <|c -> 3, d -> 4|>}, {a, d})", //
        "{<|b->2|>,<|c->3|>}");
    check("KeyDrop({{a -> 1, b -> 2}, {b -> 3}}, {b})", //
        "{<|a->1|>,<||>}");

    check(" KeyDrop({<|a -> 1, b -> 2|>, {b -> 3, c -> 3}}, b)", //
        "{<|a->1|>,<|c->3|>}");
    check("KeyDrop({a, d})[<|a -> 1, b -> 2, c -> 3, d -> 4|>]", //
        "<|b->2,c->3|>");

    check("productInfo = <|\n" //
        + "  \"Name\" -> \"Widget X\",\n" //
        + "  \"Price\" -> 19.99,\n" //
        + "  \"InStock\" -> True,\n" //
        + "  \"SupplierID\" -> \"SUP123\"\n" //
        + "|>;", //
        "");

    check("KeyDrop(productInfo, {\"SupplierID\", \"InStock\"})", //
        "<|Name->Widget X,Price->19.99|>");
  }

  @Test
  public void testKeyExistsQ() {
    check("KeyExistsQ(<|1->U,2->V|>, 1)", //
        "True");
    check("KeyExistsQ(<|1->U,2->V|>, V)", //
        "False");

    check("KeyExistsQ(a)[<|a -> x, b -> y, c -> z|>]", //
        "True");
    check("KeyExistsQ(<|a -> x, b -> y, c -> z|>, a)", //
        "True");
    check("KeyExistsQ(<|a -> x, b -> y, c -> z|>, d)", //
        "False");

    check("KeyExistsQ({a -> x, b -> y, c -> z}, a)", //
        "True");
    check("KeyExistsQ({a -> x, b -> y, c -> z}, d)", //
        "False");
  }

  @Test
  public void testKeyTake() {
    check("r = {beta -> 4, alpha -> 2, x -> 4, z -> 2, w -> 0.8};", //
        "");
    check("KeyTake(r, {alpha,x})", //
        "<|Alpha->2,x->4|>");

    // operator form
    check("KeyTake({a, e})[<|a -> b, c -> d, e -> f, g -> h|>]", //
        "<|a->b,e->f|>");

    check("KeyTake({<|a -> 1, b -> 2|>, <|b -> 2, c -> 3|>}, {a, b})", //
        "{<|a->1,b->2|>,<|b->2|>}");
    check("KeyTake({1 -> 2, 2 -> 4, 3 -> 9, 4 -> 16, 5 -> 25}, {2, 3})", //
        "<|2->4,3->9|>");
    check("KeyTake({{1 -> 2, 2 -> 4, 3 -> 9}, {4 -> 16, 5 -> 25}}, {2, 3})", //
        "{<|2->4,3->9|>,<||>}");
    check("KeyTake({a -> b, b -> c, c -> d}, b)", //
        "<|b->c|>");
    check("KeyTake(<|a -> 1, b -> 2, c -> 3|>, {a, b})", //
        "<|a->1,b->2|>");
  }

  @Test
  public void testKeyValueMap() {
    check("KeyValueMap(f)[<|a -> 1, b -> 2, c -> 3|>]", //
        "{f(a,1),f(b,2),f(c,3)}");
    check("KeyValueMap(List, <|a -> 1, b -> 2|>)", //
        "{{a,1},{b,2}}");
  }

  @Test
  public void testLookup() {
    check("rmatRowNames=<|\"A\"->1,\"B\"->2,\"C\"->3,\"D\"->4|>", //
        "<|A->1,B->2,C->3,D->4|>");
    check("rowNames=<|\"f\"->1,\"g\"->2,\"D\"->3|>", //
        "<|f->1,g->2,D->3|>");
    check("Lookup(rowNames,Keys(rmatRowNames),None)", //
        "{None,None,None,3}");

    check("Lookup(a)@ <|a -> 1|>", //
        "1");
    check("Lookup({a -> 1, b -> 2}, b)", //
        "2");
    check("Lookup({{a -> 1, b -> 2}, {a -> 3}}, a)", //
        "{1,3}");
    check("Lookup(<|a -> 1, b -> 2|>, a)", //
        "1");
    check("Lookup(<|a -> 1, b -> 2|>, c)", //
        "Missing(KeyAbsent,c)");
    check("Lookup(<|a -> 1, b -> 2|>, c, 42)", //
        "42");
    check("Lookup(<|a -> 1, b -> 2|>, b, Print(\"unevaluated\"))", //
        "2");
    check("Lookup({<|a -> 1, b -> 2|>,<|a -> 3, b -> 4|>,<|a -> 5, b -> 6|>}, a)", //
        "{1,3,5}");
    check("Lookup({<|a -> 1, b -> 2|>,<|a -> 3, b -> 4|>,<|a -> 5, b -> 6|>}, b)", //
        "{2,4,6}");
    check("Lookup({<|a -> 1, b -> 2|>,<|a -> 3, b -> 4|>,<|a -> 5, b -> 6|>}, {a,b})", //
        "{{1,2},{3,4},{5,6}}");
    check("Lookup(<|a -> 1, b -> 2|>, a)", //
        "1");
    check("Lookup(<|a -> 1, b -> 2|>, a)", //
        "1");
  }

  @Test
  public void testMerge() {
    check("Merge({<|x->1|>, x->2, x->3, {{y->4, <|a -> x|>},z->5}}, Identity)", //
        "<|x->{1,2,3},y->{4},a->{x},z->{5}|>");
    check("Merge({<|x->1|>, x->2, x->3, {{y->4},z->5}}, Identity)", //
        "<|x->{1,2,3},y->{4},z->{5}|>");
    check("Merge({<|x->1|>, x->2, x->3, {y->4}}, Identity)", //
        "<|x->{1,2,3},y->{4}|>");
    // Merge: The argument test is not a valid list of Associations or rules or list of rules.
    check("Merge({<|a -> x|>, test, a -> y, {b -> z}}, Identity)", //
        "Merge({<|a->x|>,test,a->y,{b->z}},Identity)");

    check("Merge({<|a -> x|>, a -> y, {b -> z}}, Identity)", //
        "<|a->{x,y},b->{z}|>");
    check("Merge({<|a -> 1, b -> 2|>, <|a -> 5, b -> 10|>}, Total)", //
        "<|a->6,b->12|>");
    check("Merge({<|a -> 1, b -> 2|>, <|b -> 4, c -> 5|>}, Identity)", //
        "<|a->{1},b->{2,4},c->{5}|>");
    check("Merge({<||>}, f)", //
        "<||>");
    check("Merge({a -> x, a -> y, b -> z}, f)", //
        "<|a->f({x,y}),b->f({z})|>");
    check("Merge({<|a -> 1|>, <|a -> 2, b -> 3|>}, Total)", //
        "<|a->3,b->3|>");
    check("Merge({}, f)", //
        "<||>");


    // operator form
    check("mrg=Merge(Total)", //
        "Merge(Total)");
    check("mrg({<|a -> 1, b -> 2|>, <|a -> 3, b -> 1|>})", //
        "<|a->4,b->3|>");

  }

  @Test
  public void testNormal() {
    check("assoc = AssociationThread({\"U\",\"V\"},{1,2}) ", //
        "<|U->1,V->2|>");
    check("Normal(assoc) ", //
        "{U->1,V->2}");
  }

  @Test
  public void testPart() {
    check("<|a->1, b->2, c->3|>[[2]] = 0.5", //
        "0.5");
    check("assoc = <|a ->  <|a -> x, b -> y, c -> z|> , b -> y, c -> z|>", //
        "<|a-><|a->x,b->y,c->z|>,b->y,c->z|>");
    check("Part[assoc,1,All]", //
        "<|a->x,b->y,c->z|>");
    check("assoc = <|a -> x, b -> y, c -> z|>", //
        "<|a->x,b->y,c->z|>");
    // All of the atom x: the head without arguments
    check("Part[assoc,1,All]", //
        "Symbol()");

    check("l = {a,b,c}", //
        "{a,b,c}");
    check("Part[l,1,All]", //
        "Symbol()");
  }

  @Test
  public void testPartAssignment() {
    // assign to an existing key
    check("myHash=<|\"A\"->1,\"B\"->2|>;myHash[[\"A\"]]=5;myHash", //
        "<|A->5,B->2|>");
    // a not existing key appends a new rule
    check("myHash=<|\"A\"->1|>;myHash[[\"B\"]]=2;myHash", //
        "<|A->1,B->2|>");
    // integer positions assign the value of the rule and preserve the key
    check("a=<|\"x\"->1,\"y\"->2|>;a[[1]]=9;a", //
        "<|x->9,y->2|>");
    check("a=<|\"x\"->1,\"y\"->2|>;a[[-1]]=9;a", //
        "<|x->1,y->9|>");
    // nested associations
    check("a=<|\"x\"-><|\"n\"->5|>|>;a[[\"x\",\"n\"]]=7;a", //
        "<|x-><|n->7|>|>");
    // association nested in a list
    check("a={<|\"k\"->{10,20}|>};a[[1,1,2]]=99;a", //
        "{<|k->{10,99}|>}");

    // Key(...) part specification
    check("a=<|\"x\"->1,\"y\"->2|>;a[[Key(\"x\")]]=9;a", //
        "<|x->9,y->2|>");
    // a list right-hand-side is assigned as the value of the rule
    check("a=<|\"A\"->1|>;a[[\"A\"]]={1,2};a", //
        "<|A->{1,2}|>");
    // Span assignment preserves the keys
    check("a=<|\"x\"->1,\"y\"->2|>;a[[1;;2]]={7,8};a", //
        "<|x->7,y->8|>");
    // an existing nested association gets replaced by the value
    check("a=<|\"x\"-><|\"n\"->5|>|>;a[[\"x\"]]=7;a", //
        "<|x->7|>");
    // an intermediate key can't be created automatically
    check("a=<|\"x\"->1|>;a[[\"B\",\"C\"]]=2;a", //
        "<|x->1|>");

    // an association applied to keys assigns the nested value
    check("a=<|\"x\"-><|\"n\"->5|>|>;a[\"x\",\"n\"]=7;a", //
        "<|x-><|n->7|>|>");
    check("a=<|\"x\"-><|\"n\"->5|>|>;a[\"x\",\"m\"]=7;a", //
        "<|x-><|n->5,m->7|>|>");
    check("a=<|\"x\"-><|\"n\"-><|\"d\"->1|>|>|>;a[\"x\",\"n\",\"d\"]=9;a", //
        "<|x-><|n-><|d->9|>|>|>");
    // an intermediate key must be mapped to a nested association
    check("a=<|\"x\"->1|>;a[\"x\",\"n\"]=7;a", //
        "<|x->1|>");
    check("a=<|\"x\"->1|>;a[\"zz\",\"n\"]=7;a", //
        "<|x->1|>");
    // as a function an association uses its arguments as the keys, Key(...) isn't unwrapped
    check("a=<|\"x\"->1|>;a[Key(\"x\")]=9;a", //
        "<|x->1,Key(x)->9|>");
  }

  @Test
  public void testAssociationAssignMissingIntermediateKey() {
    // WMA: a = <||>; a["k", "s"] = 7 prints Set::kval and leaves the association unchanged
    check("a=<||>;a[\"k\",\"s\"]=7;a", //
        "<||>", //
        "Set: The value for the key k does not exist.");
    // WMA: a value which isn't an association stays unchanged without a message
    check("c=<|\"k\"->1|>;c[\"k\",\"s\"]=7;c", //
        "<|k->1|>");
  }

  @Test
  public void testAssociationAssignCurriedKeys() {
    // r["p"]["s"] = v sets the same nested value as r["p", "s"] = v
    check("r=<|\"p\"-><|\"q\"->1,\"s\"->2|>|>;r[\"p\"][\"s\"]=5;r", //
        "<|p-><|q->1,s->5|>|>");
    // the value of the assignment is the right-hand side, and a missing last key is added
    check("r=<|\"p\"-><|\"q\"->1|>|>;{r[\"p\"][\"t\"]=6,r}", //
        "{6,<|p-><|q->1,t->6|>|>}");
    // three levels of symbol keys
    check("w=<|u-><|v-><|z->1|>|>|>;w[u][v][z]=2;w[u][v][z]", //
        "2");
    // a missing intermediate key leaves the association as it was
    check("w=<|u-><|v->1|>|>;w[k][v]=2;w", //
        "<|u-><|v->1|>|>");
    // a delayed value is evaluated when the key is read
    check("cnt=0;r=<|\"p\"-><|\"q\"->1|>|>;r[\"p\"][\"q\"]:=cnt;cnt=3;r[\"p\"][\"q\"]", //
        "3");
    // the local copy of a Module variable changes, the global value does not
    check("h0=<|k-><|1->0|>|>;tst[x_]:=Module({m=x},m[k][1]=5;m);{tst[h0],h0}", //
        "{<|k-><|1->5|>|>,<|k-><|1->0|>|>}");
    // the inner value is no association: the assignment is to 1[1], whose tag Integer is
    // protected (Set::write), and the association stays as it was
    check("w=<|u->1|>;w[u][1]=2;w", //
        "<|u->1|>");
    // a curried definition on a symbol without an association value stays a sub-value
    check("sv[1][2]=3;{sv[1][2],sv[1][3]}", //
        "{3,sv(1)[3]}");
  }

  @Test
  public void testAssociationApplication() {
    // an association applied to keys looks up the keys one after another
    check("assoc=<|\"outer\"-><|\"inner\"->8|>|>;assoc[[\"outer\",\"inner\"]]", //
        "8");
    check("assoc=<|\"outer\"-><|\"inner\"->8|>|>;assoc[\"outer\",\"inner\"]", //
        "8");
    check("assoc=<|\"a\"->1|>;assoc[\"a\"]", //
        "1");
    check("data=<|\"a\"-><|\"n\"->4,\"x\"->1.|>|>;h=data(\"a\");h[\"n\"]", //
        "4");
    check("data=<|\"a\"-><|\"n\"->4,\"x\"->1.|>|>;data(\"a\")[\"x\"]", //
        "1.0");
    check("data=<|\"a\"-><|\"list\"->{1,2,3},\"n\"->7|>|>;data[\"a\"][\"n\"]", //
        "7");
    check("data=<|\"a\"-><|\"s\"->\"x,y\",\"n\"->2|>|>;data[\"a\"][\"n\"]", //
        "2");
    check("data=<|\"a\"-><|\"n\"->4,\"x\"->1.|>|>;data[\"a\"]", //
        "<|n->4,x->1.0|>");

    // a key which isn't mapped to a nested association returns the expression unevaluated
    check("<|\"a\"->1|>[\"a\",\"b\"]", //
        "<|a->1|>[a,b]");
    check("assoc=<|\"o\"-><|\"i\"->8|>|>;assoc[\"o\",\"i\",\"j\"]", //
        "<|o-><|i->8|>|>[o,i,j]");
    check("assoc=<|\"o\"-><|\"i\"->8|>|>;assoc[\"zz\",\"i\"]", //
        "<|o-><|i->8|>|>[zz,i]");
    // a missing last key is reported as Missing(KeyAbsent,...)
    check("assoc=<|\"o\"-><|\"i\"->8|>|>;assoc[\"o\",\"zz\"]", //
        "Missing(KeyAbsent,zz)");
    // as a function an association uses its arguments as the keys, Key(...) isn't unwrapped
    check("<|\"x\"-><|\"n\"->1|>|>[Key(\"x\"),\"n\"]", //
        "<|x-><|n->1|>|>[Key(x),n]");
    check("a=<|\"x\"->1|>;a[]", //
        "<|x->1|>[]");
  }

  @Test
  public void testPartAll() {
    check(
        "assoc=<|Rule(\"RowNames\", List(\"a\", \"b\", \"c\", \"d\" )),Rule(\"ColumnNames\", List(\"a\", \"b\", \"c\", \"d\", \"e\"))|>", //
        "<|RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}|>");

    check("Part(assoc,{1,2})", //
        "<|RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}|>");
    check("Part(assoc,{1,2},All)", //
        "<|RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}|>");
    check("Part(assoc,{1,1})", //
        "<|RowNames->{a,b,c,d}|>");
    check("Part(assoc,{1,1},All)", //
        "<|RowNames->{a,b,c,d}|>");
  }

  @Test
  public void testPartAllList() {
    check(
        "l ={Rule(\"RowNames\", List(\"a\", \"b\", \"c\", \"d\" )),Rule(\"ColumnNames\", List(\"a\", \"b\", \"c\", \"d\", \"e\"))}", //
        "{RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}}");

    check("Part(l,{1,2})", //
        "{RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}}");
    check("Part(l,{1,2},All)", //
        "{RowNames->{a,b,c,d},ColumnNames->{a,b,c,d,e}}");
    check("Part(l,{1,1})", //
        "{RowNames->{a,b,c,d},RowNames->{a,b,c,d}}");
    check("Part(l,{1,1},All)", //
        "{RowNames->{a,b,c,d},RowNames->{a,b,c,d}}");
    // TODO
    // check("Part(l,{1,1},All,All)", //
    // "{String()->{a,b,c,d},String()->{a,b,c,d}}");
    // check("Part(l,{1,1},All,All,All)", //
    // "{String()->{String(),String(),String(),String()},String()->{String(),String(),String(),String()}}");
  }

  @Test
  public void testPartAllAssociation() {
    check(
        "people = <|\r\n" + "236234 -> <|\"name\" -> \"bob\", \"age\" -> 20, \"sex\" -> \"M\"|>, \n"
            + "253456 -> <|\"name\" -> \"sue\", \"age\" -> 25, \"sex\" -> \"F\"|>, \n"
            + "323442 -> <|\"name\" -> \"ann\", \"age\" -> 18, \"sex\" -> \"F\"|>\n" + "|>;", //
        "");
    check("people[[All, \"age\"]]", //
        "<|236234->20,253456->25,323442->18|>");
    check("people[[ All, \"sex\" ]]", //
        "<|236234->M,253456->F,323442->F|>");
    check("people[[ Key[323442], \"age\" ]]", //
        "18");
    check("people[[ Key[323442], {\"age\",\"sex\"} ]]", //
        "<|age->18,sex->F|>");
  }

  @Test
  public void testPrependTo() {
    check("x = <|1 :> a, 2 :> b|>;PrependTo(x, 4 -> d)", //
        "<|4->d,1:>a,2:>b|>");
    check("x = <|1 :> a, 2 :> b|>;PrependTo(x, 4 -> d);PrependTo(x, 2 :> d)", //
        "<|2:>d,4->d,1:>a|>");
    check("x = <|1 -> a, 2 -> b|>;PrependTo(x, 4 -> d)", //
        "<|4->d,1->a,2->b|>");
  }

  final static String timing1 = "GetKey(assoc_, index_) := First @ Keys @ Take(assoc, {index});\n"
      + "a = 100*100;\r\n" + "k = Table(i, {i, a}); \n" + "v = RandomReal({0, 1000000}, {a}); \n"
      + "assoc = Association(MapThread(Rule, {k, v})); \n"
      + "Print(AbsoluteTiming(Keys(assoc)[[10000]]) );\n"
      + "Print(AbsoluteTiming(GetKey(assoc, 10000)) )";

  @Test
  public void testTiming() {
    check(timing1, //
        "");
  }

  @Test
  public void testSet() {
    check("yy=<||>;For(i=2023,i<=2025,i++,yy(i)=i-1);yy", //
        "<|2023->2022,2024->2023,2025->2024|>");
  }

  @Test
  public void testLookUp() {
    check(
        "a=Association();b=Association(); For(i = 2021, i <= 2035, i++, a(i) = i; b(i) = a(i) + 10);b", //
        "<|2021->2031,2022->2032,2023->2033,2024->2034,2025->2035,2026->2036,2027->2037,\n"
            + "2028->2038,2029->2039,2030->2040,2031->2041,2032->2042,2033->2043,2034->2044,\n"
            + "2035->2045|>");
    check(
        "a=Association[];b=Association[]; For[i = 2021, i <= 2035, i++, a[i] = i; b[i] = a[i] + 10];b", //
        "<|2021->2031,2022->2032,2023->2033,2024->2034,2025->2035,2026->2036,2027->2037,\n"
            + "2028->2038,2029->2039,2030->2040,2031->2041,2032->2042,2033->2043,2034->2044,\n"
            + "2035->2045|>");
    check("a=Association();b=Association();" //
        + "For(i = 2021, i <= 2035, i++, " //
        + "a(i) = i;" //
        + "b(i) = LookUp(a,i) + 10);" //
        + "b", //
        "<|2021->2031,2022->2032,2023->2033,2024->2034,2025->2035,2026->2036,2027->2037,\n"
            + "2028->2038,2029->2039,2030->2040,2031->2041,2032->2042,2033->2043,2034->2044,\n"
            + "2035->2045|>");
  }

  @Test
  public void testForLoop001() {
    check("b=Association();b(2020)=12/2;For(i = 2021, i <= 2035, i++, b(i) = N(i/2) );b", //
        "<|2020->6,2021->1010.5,2022->1011.0,2023->1011.5,2024->1012.0,2025->1012.5,2026->1013.0,\n"
            + "2027->1013.5,2028->1014.0,2029->1014.5,2030->1015.0,2031->1015.5,2032->1016.0,\n"
            + "2033->1016.5,2034->1017.0,2035->1017.5|>");
    check("b=Association();b(2020)=12/2;For(i = 2021, i <= 2035, i++, b(i) = i/2.0);b", //
        "<|2020->6,2021->1010.5,2022->1011.0,2023->1011.5,2024->1012.0,2025->1012.5,2026->1013.0,\n"
            + "2027->1013.5,2028->1014.0,2029->1014.5,2030->1015.0,2031->1015.5,2032->1016.0,\n"
            + "2033->1016.5,2034->1017.0,2035->1017.5|>");
    check("b=Association();b(2020)=12/2;For(i = 2021, i <= 2035, i++, b(i) = i/2);b", //
        "<|2020->6,2021->2021/2,2022->1011,2023->2023/2,2024->1012,2025->2025/2,2026->\n"
            + "1013,2027->2027/2,2028->1014,2029->2029/2,2030->1015,2031->2031/2,2032->1016,\n"
            + "2033->2033/2,2034->1017,2035->2035/2|>");
  }

  @Test
  public void testForLoop002() {
    check("assoc=Association();For(i = 1, i <= 10, i++, assoc(i) = i);assoc", //
        "<|1->1,2->2,3->3,4->4,5->5,6->6,7->7,8->8,9->9,10->10|>");
    check("Keys(assoc)", //
        "{1,2,3,4,5,6,7,8,9,10}");
  }

  @Test
  public void testTimes() {
    // issue 728
    check("Association[2025->10, 2026->11] * Association[2025->10, 2026->20]", //
        "<|2025->100,2026->220|>");
  }

  @Test
  public void testPlus() {
    // issue 728

    // message: Association: The arguments <|2025->10,2026->11|> and <|2025->10,2027->20|> in
    // <|2025->10,2026->11|>+<|2025->10,2027->20|> are incompatible.
    check("<|2025->10, 2026->11|> + <|2025->10, 2027->20 |>", //
        "<|2025->10,2026->11|>+<|2025->10,2027->20|>");
    // other keys make the associations incompatible, also when their lengths differ
    // message: Association: The arguments <|2025->10,2026->11|> and <|2025->10,2026->20,2027->2|>
    // in <|2025->10,2026->11|>+<|2025->10,2026->20,2027->2|> are incompatible.
    check("<|2025->10, 2026->11|> + <|2025->10, 2026->20, 2027->2|>", //
        "<|2025->10,2026->11|>+<|2025->10,2026->20,2027->2|>");

    check("<|2025->10, 2026->11|> + <|2025->10, 2026->20|>", //
        "<|2025->20,2026->31|>");
    check("<|2025->10, 2026->11|> + <|2025->10, 2026:>20|>", //
        "<|2025->20,2026:>11+20|>");
    check("<|2025:>10, 2026->11|> + <|2025->10, 2026->20|>", //
        "<|2025->20,2026->31|>");
  }

  @Test
  public void testSubtract() {
    // issue 728
    check("<|2025->10, 2026->11|> - <|2025->10, 2026->20|>", //
        "<|2025->0,2026->-9|>");
  }

  @Test
  public void testDivide() {
    // issue 728
    check("<|2025->10, 2026->11|> / <|2025->10, 2026->20|>", //
        "<|2025->1,2026->11/20|>");
  }

  @Test
  public void testValues() {
    // Values() gives the list of values of an association
    check("Values(<|\"a\" -> 1, \"b\" -> 2|>)", //
        "{1,2}");
  }

  @Test
  public void testLookupExtended() {
    // Lookup() using a default value
    check("Lookup(<|\"a\" -> 1|>, \"z\", 0)", //
        "0");
    // Lookup() threading over a list of associations
    check("Lookup({<|\"a\" -> 1, \"b\" -> 2|>, <|\"a\" -> 3|>}, \"a\", 0)", //
        "{1,3}");
  }

  @Test
  public void testKeyPresence() {
    // KeyMemberQ() and KeyFreeQ() test presence of a key
    check("KeyMemberQ(<|\"a\" -> 1|>, \"a\")", //
        "True");
    check("KeyFreeQ(<|\"a\" -> 1|>, \"b\")", //
        "True");
  }

  @Test
  public void testKeyUnion() {
    // KeyUnion() pads every association to the union of all their keys
    check("KeyUnion({<|\"a\" -> 1, \"b\" -> 2|>, <|\"b\" -> 3, \"c\" -> 4|>})", //
        "{<|a->1,b->2,c->Missing(KeyAbsent,c)|>,<|a->Missing(KeyAbsent,a),b->3,c->4|>}");
    check("KeyUnion({<|a -> 1, b -> 2, c -> 3|>, <|b -> y|>},#^2 &)", //
        "{<|a->1,b->2,c->3|>,<|a->a^2,b->y,c->c^2|>}");
    check("KeyUnion({<|a -> 1, b -> 2, c -> 3|>, <|b -> y|>},f)", //
        "{<|a->1,b->2,c->3|>,<|a->f(a),b->y,c->f(c)|>}");
    check("KeyUnion({<|a->1,b->2|>,<|b->3,c->4|>})", //
        "{<|a->1,b->2,c->Missing(KeyAbsent,c)|>,<|a->Missing(KeyAbsent,a),b->3,c->4|>}");
    check("KeyUnion({<|a->1|>,<|b->2|>})", //
        "{<|a->1,b->Missing(KeyAbsent,b)|>,<|a->Missing(KeyAbsent,a),b->2|>}");
  }

  @Test
  public void testKeyIntersection() {
    // KeyIntersection() restricts every association to the keys common to all of them
    check("KeyIntersection({<|a->1,b->2|>,<|b->3,c->4|>})", //
        "{<|b->2|>,<|b->3|>}");
    check("KeyIntersection({<|a->1|>,<|b->2|>})", //
        "{<||>,<||>}");
    // the keys of the first association determine the order
    check("KeyIntersection({<|b->1,a->2,c->3|>,<|a->4,b->5|>})", //
        "{<|b->1,a->2|>,<|b->5,a->4|>}");
    // lists of rules are treated like associations
    check("KeyIntersection({{a->1,b->2},<|b->3,c->4|>})", //
        "{<|b->2|>,<|b->3|>}");
    check("KeyIntersection({<|a->1,b->2|>})", //
        "{<|a->1,b->2|>}");
    check("KeyIntersection({})", //
        "{}");
    // unevaluated if an element isn't an association or a list of rules
    check("KeyIntersection({<|a->1|>,x})", //
        "KeyIntersection({<|a->1|>,x})");
  }

  @Test
  public void testKeyComplement() {
    // KeyComplement() keeps the rules of the first association whose keys appear in no other one
    check("KeyComplement({<|a->1,b->2,c->5|>,<|b->3|>,<|c->4|>})", //
        "<|a->1|>");
    check("KeyComplement({<|a->1,b->2|>,<|b->3,c->4|>})", //
        "<|a->1|>");
    check("KeyComplement({<|a->1,b->2|>,<|a->3,b->4|>})", //
        "<||>");
    // lists of rules are treated like associations
    check("KeyComplement({{a->1,b->2},{b->3}})", //
        "<|a->1|>");
    check("KeyComplement({<|a->1,b->2|>})", //
        "<|a->1,b->2|>");
    check("KeyComplement({})", //
        "<||>");
    // unevaluated if an element isn't an association or a list of rules
    check("KeyComplement({<|a->1|>,x})", //
        "KeyComplement({<|a->1|>,x})");
  }

  @Test
  public void testGatherBy() {
    // GatherBy() gathers elements into sublists based on a function
    check("GatherBy({1, 2, 3, 4, 5, 6}, EvenQ)", //
        "{{1,3,5},{2,4,6}}");
  }

  @Test
  public void testDescriptiveStatistics() {
    // Statistical functions reduce over an association's values
    check("MinMax(<|\"a\" -> 3, \"b\" -> 1, \"c\" -> 9|>)", //
        "{1,9}");
    check("Mean(<|\"a\" -> 2, \"b\" -> 4, \"c\" -> 6|>)", //
        "4");
    check("Median(<|\"a\" -> 1, \"b\" -> 3, \"c\" -> 5|>)", //
        "3");
    check("Variance(<|\"a\" -> 2, \"b\" -> 4, \"c\" -> 6|>)", //
        "4");
    check("StandardDeviation(<|\"a\" -> 2, \"b\" -> 4, \"c\" -> 6|>)", //
        "2");
  }

  @Test
  public void testTallyCommonest() {
    // Tally() and Commonest() act on values
    check("Tally(<|\"a\" -> 1, \"b\" -> 1, \"c\" -> 2|>)", //
        "{{1,2},{2,1}}");
    check("Commonest(<|\"a\" -> 1, \"b\" -> 1, \"c\" -> 2|>)", //
        "{1}");
  }

  @Test
  public void testTakeWhile() {
    // TakeWhile() and LengthWhile() act on the leading run of values
    check("TakeWhile(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 5, \"d\" -> 1|>, # < 3 &)", //
        "<|a->1,b->2|>");
    check("TakeWhile({\"a\" -> 1, \"b\" -> 2, \"c\" -> 5, \"d\" -> 1}, # < 3 &)", //
        "{}");
    check("LengthWhile(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 5|>, # < 3 &)", //
        "2");
  }

  @Test
  public void testPatternOperations() {
    // Pattern operations act on the values of an association
    check("Cases(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, x_ /; x > 1)", //
        "{2,3}");
    check("Count(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, x_ /; x > 1)", //
        "2");
    check("DeleteCases(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, x_ /; x > 1)", //
        "<|a->1|>");
  }

  @Test
  public void testExtremes() {
    // Top-N and extremes by value
    check("TakeLargest(<|\"a\" -> 3, \"b\" -> 9, \"c\" -> 1, \"d\" -> 6|>, 2)", //
        "<|b->9,d->6|>");
    check("MaximalBy(<|\"a\" -> 1, \"b\" -> 3, \"c\" -> 3|>, Identity)", //
        "<|b->3,c->3|>");
  }

  @Test
  public void testDeleteMissingDuplicates() {
    // DeleteMissing() and DeleteDuplicates() operations
    check("DeleteMissing(Lookup(<|\"a\" -> 1, \"b\" -> 2|>, {\"a\", \"z\", \"b\"}))", //
        "{1,2}");
    check("DeleteDuplicates(<|\"a\" -> 1, \"b\" -> 1, \"c\" -> 2, \"d\" -> 2, \"e\" -> 3|>)", //
        "<|a->1,c->2,e->3|>");
  }

  @Test
  public void testStructuralModification() {
    // ReplacePart(), Delete() and MapAt() target specific keys or positions
    check(
        "ReplacePart(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, {{Key(\"a\")} -> 10, {Key(\"c\")} -> 30})", //
        "<|a->10,b->2,c->30|>");
    check("Delete(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, {\"b\"})", //
        "<|a->1,c->3|>");
    check("Delete(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, {Key(\"b\")})", //
        "<|a->1,c->3|>");
    check("Delete(<|\"a\" -> <|\"x\" -> 5, \"y\" -> 6|>|>, {Key(\"a\"), Key(\"x\")})", //
        "<|a-><|y->6|>|>");
    check("MapAt(#^2 &, <|\"a\" -> 3, \"b\" -> 4|>, \"b\")", //
        "<|a->3,b->16|>");
    check("p = <|\"a\" -> 1, \"b\" -> 9|>; MapAt(-# &, p, First(Position(p, 9)))", //
        "<|a->1,b->-9|>");
  }

  @Test
  public void testReplacePartAssociation() {
    // multiple key based positions using Key(...)
    check(
        "ReplacePart(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, {{Key(\"a\")} -> 10, {Key(\"c\")} -> 30})", //
        "<|a->10,b->2,c->30|>");
    // single Key(...) position specification (not wrapped in a list)
    check("ReplacePart(<|\"a\" -> 1, \"b\" -> 2|>, Key(\"b\") -> 20)", //
        "<|a->1,b->20|>");
    // bare string key as position specification
    check("ReplacePart(<|\"a\" -> 1, \"b\" -> 2|>, {\"a\"} -> 99)", //
        "<|a->99,b->2|>");
    // symbol keys
    check("ReplacePart(<|a -> 1, b -> 2, c -> 3|>, {Key(b)} -> 20)", //
        "<|a->1,b->20,c->3|>");
    // integer (positional) specification still works for associations
    check("ReplacePart(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, 2 -> 20)", //
        "<|a->1,b->20,c->3|>");
    // negative integer position
    check("ReplacePart(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, -1 -> 30)", //
        "<|a->1,b->2,c->30|>");
    // nested key positions into a nested association
    check("ReplacePart(<|\"a\" -> <|\"x\" -> 5, \"y\" -> 6|>|>, {Key(\"a\"), Key(\"x\")} -> 50)", //
        "<|a-><|x->50,y->6|>|>");
    // nested key into a list value
    check("ReplacePart(<|\"a\" -> {10, 20, 30}|>, {Key(\"a\"), 2} -> 99)", //
        "<|a->{10,99,30}|>");
    // absent key leaves the association unchanged
    check("ReplacePart(<|\"a\" -> 1, \"b\" -> 2|>, {Key(\"z\")} -> 99)", //
        "<|a->1,b->2|>");
  }

  @Test
  public void testReplacePartList() {
    // nested integer positions for lists still work
    check("ReplacePart({{1, 2}, {3, 4}}, {2, 1} -> 99)", //
        "{{1,2},{99,4}}");
    check("ReplacePart({a, b, c, d}, {{1}, {3}} -> x)", //
        "{x,b,x,d}");
  }

  @Test
  public void testPosition() {
    // Position() maps matches inside the values
    check("Position(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 1|>, 1) // InputForm", //
        "{{Key(\"a\")},{Key(\"c\")}}");
    check("Position(<|\"a\" -> {1, 2}, \"b\" -> 3, \"c\" -> 1|>, 1) // InputForm", //
        "{{Key(\"a\"),1},{Key(\"c\")}}");
    check("Extract(<|\"a\" -> {10, 20}|>, {Key(\"a\"), 2})", //
        "20");
  }

  @Test
  public void testPredicates() {
    // Predicate tests verify logic against the values
    check("AllTrue(<|\"a\" -> 2, \"b\" -> 4|>, EvenQ)", //
        "True");
    check("AnyTrue({1, 3, 4}, EvenQ)", //
        "True");
    check("NoneTrue({1, 3, 5}, EvenQ)", //
        "True");
    check("MemberQ(<|\"a\" -> 1, \"b\" -> 2|>, 2)", //
        "True");
  }

  @Test
  public void testOrderingAndAggregation() {
    // Ordering and aggregation computations acting on the values
    check("Sort(<|\"a\" -> 3, \"b\" -> 1, \"c\" -> 2|>)", //
        "<|b->1,c->2,a->3|>");
    check("SortBy(<|\"a\" -> {9}, \"b\" -> {1}|>, First)", //
        "<|b->{1},a->{9}|>");
    check("Total(<|\"a\" -> 3, \"b\" -> 1, \"c\" -> 2|>)", //
        "6");
    check("Join(<|\"a\" -> 1, \"b\" -> 2|>, <|\"b\" -> 3, \"c\" -> 4|>)", //
        "<|a->1,b->3,c->4|>");
  }

  @Test
  public void testKeyOperations() {
    // KeySortBy() sorts by function applied to each key
    check("KeySortBy(<|\"bbb\" -> 1, \"a\" -> 2, \"cc\" -> 3|>, StringLength)", //
        "<|a->2,cc->3,bbb->1|>");
    check("KeyMap(f, <|1 -> 10, 2 -> 20|>)", //
        "<|f(1)->10,f(2)->20|>");
  }

  @Test
  public void testCountsByPositionIndex() {
    // CountsBy() tallies elements, PositionIndex() maps distinct elements
    check("CountsBy(Range(10), EvenQ)", //
        "<|False->5,True->5|>");
    check("PositionIndex({a, b, a, c, a, b})", //
        "<|a->{1,3,5},b->{2,6},c->{4}|>");
  }

  @Test
  public void testIteration() {
    // Iterator-driven builtins walk an association's values
    check("Table(v^2, {v, <|\"a\" -> 2, \"b\" -> 3|>})", //
        "{4,9}");
    check("Sum(v, {v, <|\"a\" -> 10, \"b\" -> 20|>})", //
        "30");
    // symbol keys, and an association as the value of a symbol
    check("Sum(v, {v, <|p -> 4, q -> 9|>})", //
        "13");
    check("asc1 = <|p -> 2, q -> 7|>; {Sum(v^2, {v, asc1}), Product(v, {v, asc1})}", //
        "{53,14}");
  }

  @Test
  public void testAppend() {
    // Append() extends an association in place
    check("Append(<|\"a\" -> 1, \"b\" -> 2|>, \"c\" -> 3)", //
        "<|a->1,b->2,c->3|>");
    check("Append(<|\"a\" -> 1|>, \"a\" -> 99)", //
        "<|a->99|>");
  }

  @Test
  public void testKeyValuePattern() {
    // KeyValuePattern() evaluation and destructuring
    check("MatchQ(<|\"a\" -> 1, \"b\" -> 2|>, KeyValuePattern({\"a\" -> _}))", //
        "True");
    check("Replace(<|\"a\" -> 5, \"b\" -> 2|>, KeyValuePattern({\"a\" -> v_}) :> v)", //
        "5");
    check("Cases({<|\"t\" -> 1|>, <|\"t\" -> 2|>, <|\"x\" -> 3|>}, KeyValuePattern({\"t\" -> _}))", //
        "{<|t->1|>,<|t->2|>}");
    check("Cases({<|\"p\" -> 3|>, <|\"p\" -> 9|>}, KeyValuePattern({\"p\" -> v_}) /; v > 5 :> v)", //
        "{9}");
  }

  @Test
  public void testStructuralExtractors() {
    // First(), Last(), Rest(), Most(), Take(), Drop() implementations
    check("First(<|\"a\" -> 10, \"b\" -> 20|>)", //
        "10");
    check("Rest(<|\"a\" -> 10, \"b\" -> 20, \"c\" -> 30|>)", //
        "<|b->20,c->30|>");
    check("Take(<|\"a\" -> 1, \"b\" -> 2, \"c\" -> 3|>, 2)", //
        "<|a->1,b->2|>");
  }

  @Test
  public void testQuery() {
    // the Query(...) operator is applied with square brackets, because in relaxed syntax mode
    // `Query(...)(expr)` is a multiplication and not a function application
    check("Query(All,\"a\")[{<|\"a\"->1,\"b\"->2|>,<|\"a\"->3,\"b\"->4|>}]", //
        "{1,3}");
    check("Query(\"a\")[<|\"a\"->1,\"b\"->2|>]", //
        "1");
    check("Query(2)[{10,20,30}]", //
        "20");
    check("Query(\"a\",2)[<|\"a\"->{10,20}|>]", //
        "20");
    check("Query(All,\"a\",2)[{<|\"a\"->{1,2}|>,<|\"a\"->{3,4}|>}]", //
        "{2,4}");
    // an operator is applied to the result of the deeper levels
    check("Query(Total,\"a\")[{<|\"a\"->1|>,<|\"a\"->3|>}]", //
        "4");
    check("Query(Mean,\"a\")[{<|\"a\"->1|>,<|\"a\"->3|>}]", //
        "2");
    check("Query(All,Total)[<|\"x\"->{1,2},\"y\"->{3,4}|>]", //
        "<|x->3,y->7|>");
    check("Query(All,f)[<|\"x\"->1,\"y\"->2|>]", //
        "<|x->f(1),y->f(2)|>");
    check("Query(Total)[<|\"a\"->1,\"b\"->2|>]", //
        "3");

    // Query() returns the expression unchanged
    check("Query()[{1,2}]", //
        "{1,2}");
    check("Query(All)[{1,2,3}]", //
        "{1,2,3}");
    check("Query(All,All)[{{1,2},{3,4}}]", //
        "{{1,2},{3,4}}");
    // All preserves the structure of the level, an operator doesn't
    check("Query(All,Total)[{{1,2},{3,4}}]", //
        "{3,7}");
    check("Query(Total,All)[{{1,2},{3,4}}]", //
        "{4,6}");
    check("Query(All,\"a\",Mean)[{<|\"a\"->{1,3}|>,<|\"a\"->{5,7}|>}]", //
        "{2,6}");
    check("Query(All,\"a\")[<|\"p\"-><|\"a\"->1|>,\"q\"-><|\"a\"->2|>|>]", //
        "<|p->1,q->2|>");
    // Key(...), Span and a list of part specifications descend into the level
    check("Query(Key(\"a\"))[<|\"a\"->1|>]", //
        "1");
    check("Query(1;;2)[{10,20,30}]", //
        "{10,20}");
    check("Query({1,3})[{10,20,30}]", //
        "{10,30}");
    // a pure function can be used as an operator
    check("Query(#^2&)[3]", //
        "9");
    // a missing key is reported as Missing(KeyAbsent,...)
    check("Query(\"zz\")[<|\"a\"->1|>]", //
        "Missing(KeyAbsent,zz)");
    // a query which can't be applied stays unevaluated
    check("Query(All,\"a\")[5]", //
        "Query(All,a)[5]");
    check("Query(\"a\")[{1,2}]", //
        "Query(a)[{1,2}]");
    check("Query(Mean,All,\"a\")[{<|\"a\"->{1,3}|>,<|\"a\"->{5,7}|>}]", //
        "Query(Mean,All,a)[{<|a->{1,3}|>,<|a->{5,7}|>}]");
    // an association or a list of operators applies each of them to the same data
    check("Query(All,<|\"id\"->\"a\",\"twice\"->(2*#b &)|>)[{<|\"a\"->1,\"b\"->2|>,<|\"a\"->3,\"b\"->4|>}]", //
        "{<|id->1,twice->4|>,<|id->3,twice->8|>}");
    check("Query({Max,Length})[{7,9,8}]", //
        "{9,3}");
    check("Query(<|\"sum\"->Total,\"n\"->Length|>,\"b\")[{<|\"a\"->1,\"b\"->2|>,<|\"a\"->3,\"b\"->4|>}]", //
        "<|sum->6,n->2|>");
    // without an argument Query(...) is an inert operator
    check("Query(All,\"a\")", //
        "Query(All,a)");
  }

  /** The JUnit setup method */
  @Override
  public void setUp() {
    super.setUp();
    Config.SHORTEN_STRING_LENGTH = 1024;
    Config.MAX_AST_SIZE = Integer.MAX_VALUE;
    EvalEngine.get().setIterationLimit(50000);
  }

  @AfterEach
  public void tearDown() throws Exception {
    // super.tearDown();
    Config.MAX_AST_SIZE = 1000000;
    Config.SHORTEN_STRING_LENGTH = 80;
  }

  /** KeyDrop takes Key off a key, which names a key that is a list; KeyTake keeps it. */
  @Test
  public void testKeyDropKeyOfList() {
    check("KeyDrop(<|{2,3}->7, 4->1|>, Key({2,3}))", //
        "<|4->1|>");
    check("KeyDrop(<|{2,3}->7, 4->1|>, {Key({2,3}), 4})", //
        "<||>");
    check("KeyTake(<|{2,3}->7, 4->1|>, Key({2,3}))", //
        "<||>");
    // a single rule is a list of one rule
    check("KeyTake(u->1, u)", //
        "<|u->1|>");
    check("KeyDrop(u->1, u)", //
        "<||>");
    check("Check(Key(), failed)", //
        "failed");
    check("Check(Key(u, v), failed)", //
        "failed");
    check("Key(u)[<|u->6|>]", //
        "6");
    check("Map(Key(u), {<|u->6|>, <|u->8|>})", //
        "{6,8}");
    // a list which mixes associations and rules is neither
    check("Check(KeyTake({<|a->1, b->2|>, a->3}, a), failed)", //
        "failed");
    check("Check(KeyDrop({<|a->1, b->2|>, a->3}, a), failed)", //
        "failed");
    check("KeyTake({<|a->1, b->2|>, <|a->3|>}, a)", //
        "{<|a->1|>,<|a->3|>}");
    check("KeyTake({a->1, b->2}, a)", //
        "<|a->1|>");
  }
}
