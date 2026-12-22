package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.ApfloatRuntimeException;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Roots of polynomials with {@link Apcomplex} coefficients.
 */

public class ApcomplexPolynomialMath
{
    // Newton's method doubles the number of correct digits with a step
    private static final int MAX_ITERATIONS = 32;

    private ApcomplexPolynomialMath()
    {
    }

    /**
     * Refines an approximation of a simple root of a polynomial with Newton's method.<p>
     *
     * The value of a polynomial next to one of its roots has as many digits cancelled as
     * the approximation has correct ones: the coefficients must have a precision of some
     * digits more than the one which is asked for.
     *
     * @param coefficients The coefficients of the polynomial, indexed by their exponent.
     * @param approximation The approximation of the root.
     * @param separation The distance of the approximation to the nearest other root: an iteration which ends farther than half of it from the approximation has found another root.
     * @param precision The precision of the result.
     *
     * @return The root.
     *
     * @throws ArithmeticException If the iteration doesn't converge, meets a zero of the derivative, or ends at another root.
     */

    public static Apcomplex root(Apcomplex[] coefficients, Apcomplex approximation, double separation, long precision)
        throws ArithmeticException, ApfloatRuntimeException
    {
        int degree = coefficients.length - 1;
        long workingPrecision = precision;
        for (Apcomplex coefficient : coefficients)
        {
            workingPrecision = Math.max(workingPrecision, coefficient.precision() == Apfloat.INFINITE ? precision : coefficient.precision());
        }
        // Fixed precision arithmetic: the significance arithmetic of Apfloat would reduce the
        // precision of the polynomial's value by every digit which cancels next to the root, and
        // a value without correct digits sends the iteration to a wrong point.
        FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(workingPrecision);
        Apcomplex seed = h.valueOf(approximation),
                  x = seed;
        Apfloat tolerance = ApfloatMath.scale(new Apfloat(1, workingPrecision, approximation.radix()), -(precision + 1));
        for (int iteration = 0; iteration < MAX_ITERATIONS; iteration++)
        {
            // Horner's scheme for the polynomial and its derivative
            Apcomplex p = h.valueOf(coefficients[degree]),
                      dp = Apcomplex.ZERO;
            for (int i = degree - 1; i >= 0; i--)
            {
                dp = h.add(h.multiply(dp, x), p);
                p = h.add(h.multiply(p, x), coefficients[i]);
            }
            if (dp.real().signum() == 0 && dp.imag().signum() == 0)
            {
                throw new ArithmeticException("Derivative of the polynomial is zero");
            }
            Apcomplex delta = h.divide(p, dp);
            x = h.subtract(x, delta);
            Apfloat absDelta = h.abs(delta),
                    absX = h.abs(x);
            if (absDelta.signum() == 0 || (absX.signum() != 0 && absDelta.compareTo(absX.multiply(tolerance)) < 0))
            {
                if (ApcomplexMath.abs(x.subtract(seed)).doubleValue() > separation / 2.0)
                {
                    throw new ArithmeticException("Newton's method left the root");
                }
                return x.precision(precision);
            }
        }
        throw new ArithmeticException("Newton's method does not converge");
    }

  /**
   * The number of real roots of a polynomial <code>f</code> of degree <code>n</code> with real
   * coefficients, proved from approximations of all its roots.
   *
   * <p>
   * There is a root within <code>n*Abs(f(z)/f'(z))</code> of every <code>z</code>. If these discs
   * around the <code>n</code> approximations have no common point, each of them has one root. A
   * root in a disc around a real number is real then, because its conjugate is a root in the same
   * disc, and a root in a disc without real numbers is not.
   *
   * @param coefficients the coefficient of <code>x^i</code> at index <code>i</code>
   * @param roots the approximations, as many as the degree
   * @param digits the right digits of the coefficients and of a calculation with them
   * @return <code>-1</code> if the discs don't tell which roots are real, for a multiple root for
   *         example
   */
  public static int provedRealRoots(Apfloat[] coefficients, Apcomplex[] roots, long digits) {
    final int degree = coefficients.length - 1;
    if (roots.length != degree || coefficients[degree].signum() == 0) {
      return -1;
    }
    final Apfloat rounding = new Apfloat("1e-" + digits, digits);
    final Apfloat[] radii = new Apfloat[degree];
    int real = 0;
    for (int k = 0; k < degree; k++) {
      final Apcomplex z = roots[k];
      final Apfloat size = ApcomplexMath.abs(z);
      Apcomplex value = coefficients[degree];
      Apcomplex derivative = Apcomplex.ZERO;
      // the sum of the absolute values of the terms: what their rounding errors refer to
      Apfloat terms = ApfloatMath.abs(coefficients[degree]);
      for (int i = degree - 1; i >= 0; i--) {
        derivative = derivative.multiply(z).add(value);
        value = value.multiply(z).add(coefficients[i]);
        terms = terms.multiply(size).add(ApfloatMath.abs(coefficients[i]));
      }
      if (derivative.isZero()) {
        return -1;
      }
      radii[k] = ApcomplexMath.abs(value).add(terms.multiply(rounding))
          .multiply(new Apfloat(degree, digits)).divide(ApcomplexMath.abs(derivative));
      if (z.imag().signum() == 0) {
        real++;
      } else if (ApfloatMath.abs(z.imag()).compareTo(radii[k]) <= 0) {
        return -1;
      }
      for (int j = 0; j < k; j++) {
        if (ApcomplexMath.abs(z.subtract(roots[j])).compareTo(radii[k].add(radii[j])) <= 0) {
          return -1;
        }
      }
    }
    return real;
  }
}
