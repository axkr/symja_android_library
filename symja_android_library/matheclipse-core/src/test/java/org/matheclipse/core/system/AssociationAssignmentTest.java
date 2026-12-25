package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Assigning keys of an association: the old and the new association share their rules and the index
 * of their keys, but a change of one of them must never show in the other.
 */
public class AssociationAssignmentTest extends ExprEvaluatorTestCase {

  @Test
  public void testLoopsOverManyKeys() {
    // each step used to pass over the whole association, some seconds for each of these loops
    final long start = System.nanoTime();
    check("s=<||>; Do(s[k]=k^2, {k,15000}); {Length(s), s[1], s[15000]}", //
        "{15000,1,225000000}");
    check("s=<||>; Do(s[{k,p}]={k,q}, {k,15000}); {Length(s), s[{7,p}]}", //
        "{15000,{7,q}}");
    check("s=AssociationThread(Range(15000)->0); Do(s[k]++, {k,15000}); Total(s)", //
        "15000");
    check("s=<|\"in\"-><||>|>; Do(s[\"in\"][k]=-k, {k,15000}); s[\"in\"][15000]", //
        "-15000");
    check("s=<||>; Do(s[[Key(k)]]=k, {k,15000}); Length(s)", //
        "15000");
    check("s=<||>; Do(AssociateTo(s,k->k), {k,15000}); Length(s)", //
        "15000");
    final long millis = (System.nanoTime() - start) / 1_000_000L;
    assertTrue(millis < 6_000L, "took " + millis + " ms");
  }

  @Test
  public void testAliasKeepsItsValue() {
    check("a=<|u->1|>; b=a; a[v]=2; b[w]=3; {a,b}", //
        "{<|u->1,v->2|>,<|u->1,w->3|>}");
    check("a=<|u->1|>; b=a; a[u]=5; {a,b}", //
        "{<|u->5|>,<|u->1|>}");
    check("a=<|u->1,v->2,w->3|>; b=a; a[u]=.; {a,b,a[w],b[w],b[u],KeyExistsQ(a,u)}", //
        "{<|v->2,w->3|>,<|u->1,v->2,w->3|>,3,3,1,False}");
    check("a=<|u->1|>; b=a; a[u]++; a[u]+=10; {a,b}", //
        "{<|u->12|>,<|u->1|>}");
    check("a=<|u->1|>; b=AssociateTo(a,v->2); a[w]=3; b[z]=4; {a,b}", //
        "{<|u->1,v->2,w->3|>,<|u->1,v->2,z->4|>}");
    check("a=<|u->1|>; b=PrependTo(a,v->2); a[w]=3; {a,b,a[u],b[u],a[w]}", //
        "{<|v->2,u->1,w->3|>,<|v->2,u->1|>,1,1,3}");
  }

  @Test
  public void testSnapshotsInAnExpression() {
    check("a=<||>; Table(a[k]=k^2; a, {k,3})", //
        "{<|1->1|>,<|1->1,2->4|>,<|1->1,2->4,3->9|>}");
    check("a=<|u->1|>; h={a,g(a)}; k=<|t->a|>; a[u]=7; {h,k,a}", //
        "{{<|u->1|>,g(<|u->1|>)},<|t-><|u->1|>|>,<|u->7|>}");
    check("a=<||>; c=(a[u]=<|v->1|>); a[u][v]=2; {a,c}", //
        "{<|u-><|v->2|>|>,<|v->1|>}");
  }

  @Test
  public void testNestedKeys() {
    check("a=<|p-><|q->1|>|>; b=a; r=a[p]; a[p][q]=2; a[p,s]=3; {a,b,r}", //
        "{<|p-><|q->2,s->3|>|>,<|p-><|q->1|>|>,<|q->1|>}");
    check("a=<|p-><|q->1|>|>; b=a; a[[Key(p),Key(q)]]=5; {a,b}", //
        "{<|p-><|q->5|>|>,<|p-><|q->1|>|>}");
  }

  @Test
  public void testLocalScopes() {
    check("a=<|u->1|>; {Block({a=a}, a[v]=2; a), a}", //
        "{<|u->1,v->2|>,<|u->1|>}");
    check("a=<|u->1|>; f(x_):=Module({m=x}, m[v]=2; m); {f(a),a,f(a)}", //
        "{<|u->1,v->2|>,<|u->1|>,<|u->1,v->2|>}");
    check("a=<|u->1|>; Block({a}, a=<||>; a[z]=9); a", //
        "<|u->1|>");
  }

  @Test
  public void testProtectedSymbolKeepsItsValue() {
    check("pa=<|u->1|>; Protect(pa); pa[v]=2; r=pa; Unprotect(pa); r", //
        "<|u->1|>");
  }

  @Test
  public void testLaterValueOfAVariable() {
    // the association stays unevaluated only as long as its variables have no values
    check("a=<||>; Do(a[k]=k+y1, {k,40}); a[41]=y2; b=a; y2=5; {a[41],Last(Values(a)),Last(Values(b))}", //
        "{5,5,5}");
    check("y1=100; {a[3],a[[4]],Total(Take(a,2))}", //
        "{103,104,203}");
    check("a=<||>; Do(a[k]=k, {k,40}); a[1]=g1(1); a[[1]]", //
        "g1(1)");
    check("g1(x_):=x+1; a[[1]]", //
        "2");
    check("a=<||>; Do(a[k]=k, {k,40}); a[41]:=y3; y3=1; r=a[41]; y3=2; {r,a[41]}", //
        "{1,2}");
    check("a=<||>; Do(AssociateTo(a,k->k), {k,40}); AssociateTo(a,{0->y4,-1->{y5}}); y5=3; " //
        + "Take(a,-2)", //
        "<|0->y4,-1->{3}|>");
    check("y4=4; a[0]", //
        "4");
  }

  @Test
  public void testNumericValues() {
    check("a=<|1->Pi|>; Do(a[k]=Sqrt(k), {k,2,30}); n=N(a); {n[1],n[2],a[1],a[2]}", //
        "{3.14159,1.41421,Pi,Sqrt(2)}");
  }

  /** Random changes of associations which are copies of each other, compared with plain maps. */
  @Test
  public void testCopiesAgainstMaps() {
    final Random random = new Random(20261225L);
    for (int round = 0; round < 40; round++) {
      final List<IAssociation> associations = new ArrayList<>();
      final List<Map<IExpr, IExpr>> maps = new ArrayList<>();
      associations.add(F.assoc());
      maps.add(new LinkedHashMap<>());
      for (int step = 0; step < 150; step++) {
        final int i = random.nextInt(associations.size());
        final IAssociation association = associations.get(i);
        Map<IExpr, IExpr> map = maps.get(i);
        final IExpr key = F.ZZ(random.nextInt(60));
        final IExpr value = F.ZZ(step);
        switch (random.nextInt(8)) {
          case 0:
            if (associations.size() < 6) {
              associations.add(association.copy());
              maps.add(new LinkedHashMap<>(map));
            }
            break;
          case 1:
            association.removeRule(key);
            map.remove(key);
            break;
          case 2:
            association.prependRule(F.Rule(key, value));
            final Map<IExpr, IExpr> prepended = new LinkedHashMap<>();
            prepended.put(key, value);
            map.remove(key);
            prepended.putAll(map);
            maps.set(i, prepended);
            break;
          case 3:
            if (!map.isEmpty()) {
              final int position = 1 + random.nextInt(map.size());
              association.setValue(position, value);
              map.put(new ArrayList<>(map.keySet()).get(position - 1), value);
            }
            break;
          case 4:
            associations.set(i, association.keySort());
            final Map<IExpr, IExpr> sorted = new LinkedHashMap<>();
            map.keySet().stream().sorted().forEach(k -> sorted.put(k, maps.get(i).get(k)));
            maps.set(i, sorted);
            break;
          default:
            association.appendRule(F.Rule(key, value));
            map.put(key, value);
        }
        for (int j = 0; j < associations.size(); j++) {
          assertSameRules(maps.get(j), associations.get(j));
        }
      }
    }
  }

  private static void assertSameRules(Map<IExpr, IExpr> map, IAssociation association) {
    assertEquals(map.size(), association.argSize());
    int position = 1;
    for (Map.Entry<IExpr, IExpr> entry : map.entrySet()) {
      assertEquals(position, association.getRulePosition(entry.getKey()));
      assertEquals(entry.getValue(), association.getValue(position));
      position++;
    }
    assertEquals(0, association.getRulePosition(F.ZZ(-1)));
  }

  @Test
  public void testSortedAssociation() {
    check("a=<|p->3,q->1,r->2|>; b=Sort(a); a[p]=0; b[s]=9; {a,b,b[p],b[q],b[r]}", //
        "{<|p->0,q->1,r->2|>,<|q->1,r->2,p->3,s->9|>,3,1,2}");
  }
}
