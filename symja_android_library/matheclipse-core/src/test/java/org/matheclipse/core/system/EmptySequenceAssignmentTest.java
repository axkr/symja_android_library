package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Assignments without a value or with several ones, as they come out of a pattern variable
 * <code>o___</code>, the shape of a list assignment, and <code>Sequence()</code> kept as an element
 * of a holding head.
 */
public class EmptySequenceAssignmentTest extends ExprEvaluatorTestCase {

  @Test
  public void testSetWithoutValue() {
    check("Set(ea); OwnValues(ea)", //
        "{HoldPattern(ea):>Sequence()}");
    check("SetDelayed(eb); OwnValues(eb)", //
        "{HoldPattern(eb):>Sequence()}");
    check("Set(ec, u, v); OwnValues(ec)", //
        "{HoldPattern(ec):>Sequence(u,v)}");
    check("SetDelayed(ed, u, v); OwnValues(ed)", //
        "{HoldPattern(ed):>Sequence(u,v)}");
    check("Set(ee(1)); {ee(1), 5}", //
        "{5}");
    check("ek = Sequence(); {ek, ew(ek, 3)}", //
        "{ew(3)}");
  }

  @Test
  public void testSequenceVariableAsAssignedValue() {
    check("ef(o___) := Block({en}, en = o; eg(en, 9)); {ef(), ef(a->1)}", //
        "{eg(9),eg(a->1,9)}");
    check("eh(o___) := (em = o; {em}); {eh(), eh(4), eh(4, 5)}", //
        "{{},{4},{4,5}}");
    check("ei(o___) := (ej(1) = o; {ej(1)}); {ei(), ei(4, 5)}", //
        "{{},{4,5}}");
    check("el(o___) := Module({q}, q := o; {q, 0}); {el(), el(4, 5)}", //
        "{{0},{4,5,0}}");
    check("ep(o___) := Module({w}, w = {1, 2, 3}; w[[2]] = o; w); {ep(), ep(7, 8)}", //
        "{{1,3},{1,7,8,3}}");
    check("Block({er}, er = Sequence(); es(er, 1))", //
        "es(1)");
  }

  @Test
  public void testSequenceVariableInScopingSpecification() {
    check("sm(o___) := Module({n = o}, {n, 9}); {sm(), sm(4), sm(4, 5)}", //
        "{{9},{4,9},{4,5,9}}");
    check("sw(o___) := With({n = o}, {n, 9}); {sw(), sw(4, 5)}", //
        "{{9},{4,5,9}}");
    check("sb(o___) := Block({n = o}, {n, 9}); {sb(), sb(4, 5)}", //
        "{{9},{4,5,9}}");
    check("sy(o___) := Module({m = 2, n = o}, {m, n}); {sy(), sy(3)}", //
        "{{2},{2,3}}");
  }

  @Test
  public void testDelayedScopingSpecification() {
    check("dc = 0; {Module({dm := ++dc}, {dm, dm}), dc}", //
        "{{1,2},2}");
    check("db = 0; {Block({dn := ++db}, {dn, dn}), db, dn}", //
        "{{1,2},2,dn}");
    check("dx = 10; {Module({dx := dx + 1}, {dx, dx}), dx}", //
        "{{11,11},10}");
    check("dm(o___) := Module({n := o}, {n, 9}); {dm(), dm(4, 5)}", //
        "{{9},{4,5,9}}");
    check("Module({a = 1}, {Module({a := 7}, a), Block({a := 8}, a), a})", //
        "{7,8,1}");
  }

  @Test
  public void testDelayedLocalDoesNotCaptureASubstitutedSymbol() {
    check("ga(v_) := Module({gm := 10}, v + gm); ga(gm + 2)", //
        "12+gm");
    check("gb(v_) := With({gw := 20}, v*gw); gb(gw + 1)", //
        "20*(1+gw)");
    check("Function(gv, Module({gp := 30}, gv + gp))[gp + 3]", //
        "33+gp");
  }

  @Test
  public void testBlockKeepsTheDelayedOuterValue() {
    check("dz = 1; dd := dz + 100; {Block({dd = 5}, dd), OwnValues(dd)}", //
        "{5,{HoldPattern(dd):>dz+100}}");
    check("dz = 1; de := dz + 200; {Block({de}, de = 5; de), OwnValues(de)}", //
        "{5,{HoldPattern(de):>dz+200}}");
    check("dk = 3; {Block({dk := 4}, dk), OwnValues(dk)}", //
        "{4,{HoldPattern(dk):>3}}");
  }

  @Test
  public void testDelayedLocalInAnIteratorAndOfTheContextPath() {
    check("Table(Block({ti := 40}, ti + 1), {ti, 2})", //
        "{41,41}");
    check("co = $ContextPath; {Block({$ContextPath := {\"aa`\"}}, $ContextPath), "
        + "$ContextPath == co}", //
        "{{aa`},True}");
  }

  @Test
  public void testTagSetAndUpSetWithoutValue() {
    check("{TagSet(ta, ha(ta))}", //
        "{}");
    check("{TagSet(tb, hb(tb), 1, 2)}", //
        "{1,2}");
    check("{TagSetDelayed(tc, hc(tc))}; {hc(tc), 0}", //
        "{0}");
    check("UpSet(hd(td)); UpValues(td)", //
        "{HoldPattern(hd(td)):>Sequence()}");
    check("{UpSet(he(te), 1, 2)}", //
        "{1,2}");
    check("UpSetDelayed(hf(tf)); UpValues(tf)", //
        "{HoldPattern(hf(tf)):>Sequence()}");
    check("tg /: hg(tg) = 7; tg /: hg(tg) =.; UpValues(tg)", //
        "{}");
  }

  @Test
  public void testListAssignmentNeedsTheSameShape() {
    check("{va, vb} = 5", //
        "5");
    check("{va, vb}", //
        "{va,vb}");
    check("{vc, vd} = Sequence(1, 2); {vc, vd}", //
        "{vc,vd}");
    check("Set({ve, vf}); {ve, vf}", //
        "{ve,vf}");
    check("{vg, vh} = {1, 2, 3}; {vg, vh}", //
        "{vg,vh}");
    // a sublist which does not fit is reported on its own, the other elements are assigned
    check("{vi, {vj, vk}} = {1, 2}; {vi, vj, vk}", //
        "{1,vj,vk}");
    check("{vs, {vt, vu}, vv} = {1, {2, 3, 4}, 5}; {vs, vt, vu, vv}", //
        "{1,vt,vu,5}");
    check("{vl, {vm, vn}} = {1, {2, 3}}; {vl, vm, vn}", //
        "{1,2,3}");
    check("vp(o___) := ({vq, vr} = o; {vq, vr}); {vp({4, 5}), vp(6, 7)}", //
        "{{4,5},{4,5}}");
  }

  @Test
  public void testInvalidLimitGivesTheValue() {
    check("{$RecursionLimit = 19, $IterationLimit = 3}", //
        "{19,3}");
  }

  @Test
  public void testAssignmentWithoutArguments() {
    check("Set()", //
        "Set()");
    check("SetDelayed()", //
        "SetDelayed()");
  }

  @Test
  public void testHeldEmptySequence() {
    check("MatchQ(HoldComplete(Sequence()), HoldComplete(_))", //
        "True");
    check("MatchQ(HoldComplete(2, Sequence()), HoldComplete(_, _))", //
        "True");
    check("MatchQ(HoldComplete(2, Sequence()), HoldComplete(_))", //
        "False");
    check("MatchQ(et(), et(_))", //
        "False");
    check("SetAttributes(eu, SequenceHold); eu(a_, b_) := {a, Hold(b)}; eu(2, Sequence())", //
        "{2,Hold()}");
  }

  @Test
  public void testEmptyHold() {
    check("{Hold(), Length(Hold()), HoldComplete(), Hold @@ {}}", //
        "{Hold(),0,HoldComplete(),Hold()}");
    check("ReleaseHold(ev(Hold()))", //
        "ev()");
  }
}
