package org.matheclipse.core.polynomials;

import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.gb.GroebnerBaseAbstract;
import edu.jas.gb.GroebnerBaseSeq;
import edu.jas.gb.ReductionSeq;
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
  public GenPolynomial<C> normalform(List<GenPolynomial<C>> Pp, GenPolynomial<C> Ap) {
    engine.checkTimeLimit();
    if (Pp == null || Pp.isEmpty() || Ap == null || Ap.isZERO()) {
      return Ap;
    }
    if (!Ap.ring.coFac.isField()) {
      throw new IllegalArgumentException("coefficients not from a field");
    }
    ReducerHeads<C> heads = new ReducerHeads<C>(Pp);
    // a step of a large basis multiplies long rational coefficients: every one tests the limit
    return heads.normalform(engine, Ap,
        (s, e, a, i, remainder) -> s.subtractMultiple(a.divide(heads.coefficient(i)),
            e.subtract(heads.terms[i]), heads.polynomials[i]));
  }
}
