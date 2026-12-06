package org.matheclipse.core.polynomials;

import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.EvalEngine;
import edu.jas.arith.BigInteger;
import edu.jas.arith.BigRational;
import edu.jas.gb.GroebnerBaseAbstract;
import edu.jas.gb.OrderedPairlist;
import edu.jas.gbufd.GroebnerBasePseudoSeq;
import edu.jas.gbufd.GroebnerBaseRational;
import edu.jas.gbufd.PseudoReductionSeq;
import edu.jas.poly.ExpVector;
import edu.jas.poly.GenPolynomial;
import edu.jas.structure.GcdRingElem;

/**
 * The pseudo reduction of the fraction free Buchberger loop, which tests the time limit of the
 * evaluation at every step of a normal form, as {@link TimeLimitedReduction} does for the
 * reduction over a field: one normal form of a large basis can take minutes.
 */
public final class TimeLimitedPseudoReduction<C extends GcdRingElem<C>>
    extends PseudoReductionSeq<C> {
  private static final long serialVersionUID = 1L;

  private final transient EvalEngine engine;

  private TimeLimitedPseudoReduction(EvalEngine engine) {
    this.engine = engine;
  }

  /** The pseudo reduction of integer polynomials for the current evaluation. */
  public static TimeLimitedPseudoReduction<BigInteger> integerReduction() {
    return new TimeLimitedPseudoReduction<BigInteger>(EvalEngine.get());
  }

  /**
   * The Groebner basis over the rational numbers, computed without fractions: the generators are
   * made integer polynomials, the S-polynomials are pseudo reduced, and the basis is made monic
   * over Q at the end. Rational coefficients would take a greatest common divisor after every
   * operation.
   */
  public static GroebnerBaseAbstract<BigRational> rationalGroebnerBase() {
    return new GroebnerBaseRational(new GroebnerBasePseudoSeq<BigInteger>(integerReduction(),
        new BigInteger(), new OrderedPairlist<BigInteger>()));
  }

  /**
   * The pseudo normal form: <code>c*Ap</code> reduced by <code>Pp</code> for a nonzero constant
   * <code>c</code>, the time limit tested at every step.
   */
  @Override
  public GenPolynomial<C> normalform(List<GenPolynomial<C>> Pp, GenPolynomial<C> Ap) {
    engine.checkTimeLimit();
    if (Pp == null || Pp.isEmpty() || Ap == null || Ap.isZERO()) {
      return Ap;
    }
    ReducerHeads<C> heads = new ReducerHeads<C>(Pp);
    boolean[] scaled = new boolean[1];
    return heads.normalform(engine, Ap, (s, e, a, i, remainder) -> {
      GenPolynomial<C> rest = reduceLeading(s, e, a, heads, i, scaled);
      if (scaled[0]) {
        remainder[0] = remainder[0].multiply(heads.coefficient(i));
      }
      return rest;
    });
  }

  /**
   * One step of the pseudo division: the leading term <code>a*e</code> of <code>s</code> removed by
   * the reducer <code>i</code>, after multiplying <code>s</code> by its head coefficient if that
   * doesn't divide <code>a</code>; <code>scaled[0]</code> tells whether it was multiplied.
   */
  private static <D extends GcdRingElem<D>> GenPolynomial<D> reduceLeading(GenPolynomial<D> s,
      ExpVector e, D a, ReducerHeads<D> heads, int i, boolean[] scaled) {
    ExpVector f = e.subtract(heads.terms[i]);
    GenPolynomial<D> reducer = heads.polynomials[i];
    D c = heads.coefficient(i);
    if (a.remainder(c).isZERO()) {
      GenPolynomial<D> sp = s.subtractMultiple(a.divide(c), f, reducer);
      if (!e.equals(sp.leadingExpVector())) {
        scaled[0] = false;
        return sp;
      }
    }
    scaled[0] = true;
    return s.scaleSubtractMultiple(c, a, f, reducer);
  }

  /**
   * Whether the pseudo normal form of <code>a</code> by <code>basis</code> is 0. The terms put
   * aside as irreducible never cancel, so the first one decides; the rest is divided by its content
   * now and then, which changes the normal form by a constant factor only, so that the scaling of
   * the pseudo division doesn't let the coefficients grow without end.
   */
  public boolean reducesToZero(List<GenPolynomial<BigInteger>> basis, GenPolynomial<BigInteger> a) {
    engine.checkTimeLimit();
    if (a == null || a.isZERO()) {
      return true;
    }
    ReducerHeads<BigInteger> heads = new ReducerHeads<BigInteger>(basis);
    boolean[] scaled = new boolean[1];
    GenPolynomial<BigInteger> s = a.copy();
    // the content is divided out when the leading coefficient has grown to twice its length: a
    // greatest common divisor of long numbers at every step would cost more than the growth
    int bitLimit = 2 * Math.max(s.leadingBaseCoefficient().getVal().bitLength(), 64);
    while (s.length() > 0) {
      engine.checkTimeLimit();
      Map.Entry<ExpVector, BigInteger> m = s.leadingMonomial();
      ExpVector e = m.getKey();
      BigInteger coefficient = m.getValue();
      int i = heads.reducer(e);
      if (i < 0) {
        return false;
      }
      s = reduceLeading(s, e, coefficient, heads, i, scaled);
      if (s.length() > 0 && s.leadingBaseCoefficient().getVal().bitLength() > bitLimit) {
        java.math.BigInteger content = java.math.BigInteger.ZERO;
        for (BigInteger value : s.getMap().values()) {
          content = content.gcd(value.getVal());
          if (content.equals(java.math.BigInteger.ONE)) {
            break;
          }
        }
        if (content.compareTo(java.math.BigInteger.ONE) > 0) {
          s = s.divide(new BigInteger(content));
        }
        if (s.length() > 0) {
          bitLimit = 2 * Math.max(s.leadingBaseCoefficient().getVal().bitLength(), 64);
        }
      }
    }
    return true;
  }
}
