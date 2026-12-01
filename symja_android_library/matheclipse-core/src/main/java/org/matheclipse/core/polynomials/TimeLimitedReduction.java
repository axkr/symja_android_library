package org.matheclipse.core.polynomials;

import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.gb.GroebnerBaseAbstract;
import edu.jas.gb.GroebnerBaseSeq;
import edu.jas.gb.ReductionSeq;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.structure.RingElem;

/**
 * The reduction of the Buchberger loop, which tests the time limit of the evaluation before every
 * normal form and inside its loop: the loops of the library test nothing, so
 * <code>TimeConstrained(GroebnerBasis(...), 1)</code> would run to its end.
 */
public final class TimeLimitedReduction<C extends RingElem<C>> extends ReductionSeq<C> {
  private static final long serialVersionUID = 1L;

  private final transient EvalEngine engine;

  private TimeLimitedReduction(EvalEngine engine) {
    this.engine = engine;
  }

  /** A sequential Buchberger algorithm which stops at the time limit of the current evaluation. */
  public static <C extends RingElem<C>> GroebnerBaseAbstract<C> groebnerBase() {
    return new GroebnerBaseSeq<C>(new TimeLimitedReduction<C>(EvalEngine.get()));
  }

  /**
   * The normal form of the sequential reduction, which also tests the time limit in its loop: one
   * normal form of a large basis can take minutes.
   */
  @Override
  @SuppressWarnings("unchecked")
  public GenPolynomial<C> normalform(List<GenPolynomial<C>> Pp, GenPolynomial<C> Ap) {
    engine.checkTimeLimit();
    if (Pp == null || Pp.isEmpty() || Ap == null || Ap.isZERO()) {
      return Ap;
    }
    if (!Ap.ring.coFac.isField()) {
      throw new IllegalArgumentException("coefficients not from a field");
    }
    GenPolynomial<C>[] p;
    synchronized (Pp) {
      p = Pp.toArray(new GenPolynomial[Pp.size()]);
    }
    // the reducers with a leading monomial, their head terms and head coefficients
    ExpVector[] headTerms = new ExpVector[p.length];
    Object[] headCoefficients = new Object[p.length];
    int l = 0;
    for (int i = 0; i < p.length; i++) {
      Map.Entry<ExpVector, C> m = p[i].leadingMonomial();
      if (m != null) {
        p[l] = p[i];
        headTerms[l] = m.getKey();
        headCoefficients[l] = m.getValue();
        l++;
      }
    }
    GenPolynomial<C> r = Ap.ring.getZERO().copy();
    GenPolynomial<C> s = Ap.copy();
    while (s.length() > 0) {
      // a step of a large basis multiplies long rational coefficients: test every one
      engine.checkTimeLimit();
      Map.Entry<ExpVector, C> m = s.leadingMonomial();
      ExpVector e = m.getKey();
      C a = m.getValue();
      int i = 0;
      while (i < l && !e.multipleOf(headTerms[i])) {
        i++;
      }
      if (i == l) {
        // irreducible
        r.doPutToMap(e, a);
        s.doRemoveFromMap(e, a);
      } else {
        s = s.subtractMultiple(a.divide((C) headCoefficients[i]), e.subtract(headTerms[i]), p[i]);
      }
    }
    return r;
  }
}
