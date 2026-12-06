package org.matheclipse.core.polynomials;

import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.structure.RingElem;

/**
 * The reducers of a normal form with a leading monomial, their head terms and head coefficients,
 * shared by the reductions of {@link TimeLimitedReduction} and {@link TimeLimitedPseudoReduction}.
 */
final class ReducerHeads<C extends RingElem<C>> {
  /** The reducers, the first {@link #length} of them with a leading monomial. */
  final GenPolynomial<C>[] polynomials;
  final ExpVector[] terms;
  final Object[] coefficients;
  final int length;

  @SuppressWarnings("unchecked")
  ReducerHeads(List<GenPolynomial<C>> reducers) {
    GenPolynomial<C>[] p;
    synchronized (reducers) {
      p = reducers.toArray(new GenPolynomial[reducers.size()]);
    }
    terms = new ExpVector[p.length];
    coefficients = new Object[p.length];
    int l = 0;
    for (int i = 0; i < p.length; i++) {
      if (p[i] == null) {
        continue;
      }
      Map.Entry<ExpVector, C> m = p[i].leadingMonomial();
      if (m != null) {
        p[l] = p[i];
        terms[l] = m.getKey();
        coefficients[l] = m.getValue();
        l++;
      }
    }
    polynomials = p;
    length = l;
  }

  /** The first reducer whose head term divides <code>e</code>, or -1. */
  int reducer(ExpVector e) {
    for (int i = 0; i < length; i++) {
      if (e.multipleOf(terms[i])) {
        return i;
      }
    }
    return -1;
  }

  @SuppressWarnings("unchecked")
  C coefficient(int i) {
    return (C) coefficients[i];
  }

  /** The reduction of a leading term which reducer <code>i</code> can remove. */
  interface Step<C extends RingElem<C>> {
    /**
     * @param s the polynomial being reduced, with the leading term <code>a*e</code>
     * @param remainder the irreducible terms so far, in a 1-element array: a step which multiplies
     *        <code>s</code> by a constant multiplies them as well
     * @return <code>s</code> without the leading term
     */
    GenPolynomial<C> reduce(GenPolynomial<C> s, ExpVector e, C a, int i,
        GenPolynomial<C>[] remainder);
  }

  /**
   * The normal form of <code>a</code>: the leading terms which a reducer divides are removed by
   * <code>step</code>, the others are put aside; the time limit is tested at every step, since one
   * normal form of a large basis can take minutes.
   */
  @SuppressWarnings("unchecked")
  GenPolynomial<C> normalform(EvalEngine engine, GenPolynomial<C> a, Step<C> step) {
    GenPolynomial<C>[] remainder = new GenPolynomial[] {a.ring.getZERO().copy()};
    GenPolynomial<C> s = a.copy();
    while (s.length() > 0) {
      engine.checkTimeLimit();
      Map.Entry<ExpVector, C> m = s.leadingMonomial();
      ExpVector e = m.getKey();
      C coefficient = m.getValue();
      int i = reducer(e);
      if (i < 0) {
        // irreducible
        remainder[0].doPutToMap(e, coefficient);
        s.doRemoveFromMap(e, coefficient);
      } else {
        s = step.reduce(s, e, coefficient, i, remainder);
      }
    }
    return remainder[0];
  }
}
