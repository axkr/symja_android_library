package org.matheclipse.core.eval;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * The calls <code>Hypergeometric2F1(a, b, b+1, z)</code>, which are
 * <code>b*z^(-b)*Beta(z, b, 1-a)</code>, written through one of them when their parameters
 * <code>a</code> and <code>b</code> differ by integers. The family satisfies two first order
 * relations with an elementary inhomogeneous part:
 *
 * <ul>
 * <li><code>F(a+1, b; b+1; z) == (b*(1-z)^(-a) - (b-a)*F(a, b; b+1; z))/a</code>
 * <li><code>F(a+1, b+1; b+2; z) == (b+1)*((1-z)^(-a) - F(a, b; b+1; z))/(a*z)</code>
 * </ul>
 *
 * The second one is the derivative <code>D(F(a, b; b+1; z), z) == b*((1-z)^(-a) - F)/z</code>, so
 * the derivative of an antiderivative written with such a call goes back to its integrand only
 * through it. <code>HypergeometricPFQ({a, b}, {c}, z)</code> is read as the same function.
 */
public final class Hypergeometric2F1BetaFamily {

  /** The largest distance of two parameters which are brought together. */
  private static final int MAX_SPAN = 8;

  /** The largest leaf count of an expression whose calls are rewritten. */
  private static final int MAX_LEAF_COUNT = 2000;

  /** A call <code>F(a, b; b+1; z)</code>. */
  private static final class Member {
    final IAST call;
    final IExpr a;
    final IExpr b;
    final IExpr z;

    Member(IAST call, IExpr a, IExpr b, IExpr z) {
      this.call = call;
      this.a = a;
      this.b = b;
      this.z = z;
    }
  }

  private Hypergeometric2F1BetaFamily() {}

  /** The call as a member of the family, or <code>null</code>. */
  private static Member member(IExpr expr, EvalEngine engine) {
    IExpr p;
    IExpr q;
    IExpr c;
    IExpr z;
    if (expr.isAST(S.Hypergeometric2F1, 5)) {
      IAST call = (IAST) expr;
      p = call.arg1();
      q = call.arg2();
      c = call.arg3();
      z = call.arg4();
    } else if (expr.isAST(S.HypergeometricPFQ, 4) && expr.first().isList2()
        && expr.second().isList1()) {
      IAST upper = (IAST) expr.first();
      p = upper.arg1();
      q = upper.arg2();
      c = ((IAST) expr.second()).arg1();
      z = ((IAST) expr).arg3();
    } else {
      return null;
    }
    if (z.isNumber() || p.isList() || q.isList() || c.isList()) {
      return null;
    }
    if (engine.evaluate(F.Subtract(c, F.Plus(q, F.C1))).isZero()) {
      return new Member((IAST) expr, p, q, z);
    }
    if (engine.evaluate(F.Subtract(c, F.Plus(p, F.C1))).isZero()) {
      return new Member((IAST) expr, q, p, z);
    }
    return null;
  }

  private static void collect(IExpr expr, List<Member> members, EvalEngine engine) {
    if (!expr.isAST()) {
      return;
    }
    Member m = member(expr, engine);
    if (m != null) {
      for (Member other : members) {
        if (other.call.equals(m.call)) {
          return;
        }
      }
      members.add(m);
      return;
    }
    for (IExpr arg : (IAST) expr) {
      collect(arg, members, engine);
    }
  }

  /**
   * <code>u - v</code> as an int, or <code>Integer.MIN_VALUE</code> if it isn't an integer of at
   * most {@link #MAX_SPAN} in absolute value. The bound keeps the differences of offsets in the
   * group arithmetic small, so no int overflow can pass the span check.
   */
  private static int offset(IExpr u, IExpr v, EvalEngine engine) {
    IExpr d = engine.evaluate(F.Subtract(u, v));
    if (!d.isInteger()) {
      return Integer.MIN_VALUE;
    }
    int k = d.toIntDefault();
    return k == Integer.MIN_VALUE || Math.abs(k) > MAX_SPAN ? Integer.MIN_VALUE : k;
  }

  /**
   * <code>true</code> if <code>expr</code> has two calls of the family with the same argument
   * <code>z</code>.
   */
  public static boolean isCandidate(IExpr expr, EvalEngine engine) {
    if (expr.leafCount() > MAX_LEAF_COUNT || expr.isFree(
        e -> e.isAST(S.Hypergeometric2F1, 5) || e.isAST(S.HypergeometricPFQ, 4), true)) {
      return false;
    }
    List<Member> members = new ArrayList<Member>();
    collect(expr, members, engine);
    for (int i = 0; i < members.size(); i++) {
      for (int j = i + 1; j < members.size(); j++) {
        if (members.get(i).z.equals(members.get(j).z)) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Write every call of a group of the family through the call of the group with the least
   * <code>b</code>, and of those the least <code>a</code>.
   *
   * @return the rewritten expression (not evaluated), or {@link F#NIL} if no group has two calls
   */
  public static @AllowNIL IExpr rewrite(IExpr expr, EvalEngine engine) {
    List<Member> members = new ArrayList<Member>();
    collect(expr, members, engine);
    Map<IExpr, IExpr> replacements = new LinkedHashMap<IExpr, IExpr>();
    boolean[] done = new boolean[members.size()];
    for (int i = 0; i < members.size(); i++) {
      if (done[i]) {
        continue;
      }
      Member first = members.get(i);
      List<Member> group = new ArrayList<Member>();
      List<int[]> offsets = new ArrayList<int[]>();
      for (int k = i; k < members.size(); k++) {
        Member m = members.get(k);
        if (done[k] || !m.z.equals(first.z)) {
          continue;
        }
        int da = offset(m.a, first.a, engine);
        int db = offset(m.b, first.b, engine);
        if (da == Integer.MIN_VALUE || db == Integer.MIN_VALUE) {
          continue;
        }
        done[k] = true;
        group.add(m);
        offsets.add(new int[] {da, db});
      }
      if (group.size() < 2) {
        continue;
      }
      // the base: the least b, and the least a which the steps down to it leave
      int b0 = Integer.MAX_VALUE;
      int bMax = Integer.MIN_VALUE;
      for (int[] o : offsets) {
        b0 = Math.min(b0, o[1]);
        bMax = Math.max(bMax, o[1]);
      }
      int a0 = Integer.MAX_VALUE;
      int aMax = Integer.MIN_VALUE;
      for (int[] o : offsets) {
        int a = o[0] - (o[1] - b0);
        a0 = Math.min(a0, a);
        aMax = Math.max(aMax, a);
      }
      if (bMax - b0 > MAX_SPAN || aMax - a0 > MAX_SPAN) {
        continue;
      }
      IExpr baseA = engine.evaluate(F.Plus(first.a, F.ZZ(a0)));
      IExpr baseB = engine.evaluate(F.Plus(first.b, F.ZZ(b0)));
      IExpr z = first.z;
      IAST base = F.Hypergeometric2F1(baseA, baseB, F.Plus(baseB, F.C1), z);
      for (int k = 0; k < group.size(); k++) {
        IExpr value = throughBase(group.get(k), offsets.get(k)[0] - a0, offsets.get(k)[1] - b0,
            base, engine);
        if (value.isNIL()) {
          replacements.clear();
          return F.NIL;
        }
        replacements.put(group.get(k).call, value);
      }
    }
    if (replacements.isEmpty()) {
      return F.NIL;
    }
    return expr.replaceAll(e -> {
      IExpr r = replacements.get(e);
      return r == null ? F.NIL : r;
    }).orElse(F.NIL);
  }

  /**
   * The member <code>F(a, b)</code> with <code>a = a0 + da</code> and <code>b = b0 + db</code> as
   * <code>A + M*F(a0, b0)</code>: first down the diagonal to <code>b0</code>, then down in
   * <code>a</code>. A step down from <code>a == 1</code> has no relation.
   */
  private static @AllowNIL IExpr throughBase(Member m, int da, int db, IAST base,
      EvalEngine engine) {
    IExpr z = m.z;
    IExpr oneMinusZ = F.Subtract(F.C1, z);
    IExpr a = m.a;
    IExpr b = m.b;
    IExpr sum = F.C0;
    IExpr factor = F.C1;
    for (int j = 0; j < db; j++) {
      // F(a,b;b+1) == b*((1-z)^(1-a) - F(a-1,b-1;b))/((a-1)*z)
      IExpr aMinus1 = engine.evaluate(F.Subtract(a, F.C1));
      if (aMinus1.isZero()) {
        return F.NIL;
      }
      IExpr c = F.Divide(b, F.Times(aMinus1, z));
      sum = F.Plus(sum, F.Times(factor, c, F.Power(oneMinusZ, F.Negate(aMinus1))));
      factor = engine.evaluate(F.Times(F.CN1, factor, c));
      a = aMinus1;
      b = engine.evaluate(F.Subtract(b, F.C1));
    }
    // the diagonal steps lower a with b
    int steps = da - db;
    for (int i = 0; i < steps; i++) {
      // F(a,b;b+1) == (b*(1-z)^(1-a) - (b-a+1)*F(a-1,b;b+1))/(a-1)
      IExpr aMinus1 = engine.evaluate(F.Subtract(a, F.C1));
      if (aMinus1.isZero()) {
        return F.NIL;
      }
      sum = F.Plus(sum,
          F.Times(factor, F.Divide(F.Times(b, F.Power(oneMinusZ, F.Negate(aMinus1))), aMinus1)));
      factor = engine.evaluate(
          F.Times(F.CN1, factor, F.Divide(F.Subtract(b, aMinus1), aMinus1)));
      a = aMinus1;
    }
    if (steps < 0) {
      return F.NIL;
    }
    return F.Plus(sum, F.Times(factor, base));
  }
}
