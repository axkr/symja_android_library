package org.matheclipse.external.apfloat;

import java.math.BigInteger;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;

/**
 * Sums over the primes whose terms have a factor <code>Log(p)</code>, from the logarithmic
 * derivative of the zeta function
 * <code>-Zeta'(n)/Zeta(n) == Sum(Log(p)/(p^n-1), {p, primes})</code>.
 */
public final class PrimeLogarithmSum {

  /** Up to this prime the terms of a large <code>n</code> are added one by one. */
  private static final double MAX_DIRECT_PRIME = 200.0;

  private PrimeLogarithmSum() {}

  /**
   * The sum <code>Sum(v(n)*L(n), {n, 2, v.length-1})</code> with
   * <code>L(n) == Sum(Log(p)/(p^n-1))</code> over all primes <code>p</code> which are not removed.
   * With the weights <code>v(n) == Sum(MoebiusMu(k)*c(n/k), {k divides n})</code> it is the sum of
   * <code>Log(p)*Sum(c(n)/p^n)</code> over these primes.
   *
   * @param v the weights; the entries at 0 and 1 and <code>null</code> entries are ignored
   * @param removedPrimes all the primes below a bound, in increasing order
   * @param precision the number of digits after the decimal point of each <code>v(n)*L(n)</code>
   * @param checkpoint called regularly; it may throw an exception to stop the calculation
   */
  public static Apfloat sum(Apfloat[] v, long[] removedPrimes, long precision,
      Runnable checkpoint) {
    final double digits = precision + 5.0;
    final int bits = (int) Math.ceil(digits * Math.log(10.0) / Math.log(2.0)) + 16;
    // a prime p > e^(digits*ln(10)/n) is below the last digit
    int direct = 2;
    while (direct < v.length && Math.exp(digits * Math.log(10.0) / direct) > MAX_DIRECT_PRIME) {
      direct++;
    }
    BigInteger[] logarithmicDerivative = alternatingSeries(direct - 1, bits, checkpoint);
    final BigInteger one = BigInteger.ONE.shiftLeft(bits);
    final BigInteger[] logs = new BigInteger[removedPrimes.length];
    for (int i = 0; i < logs.length; i++) {
      logs[i] = log(removedPrimes[i], bits);
    }
    Apfloat sum = Apfloat.ZERO;
    for (int n = 2; n < v.length; n++) {
      if (v[n] == null || v[n].signum() == 0) {
        continue;
      }
      checkpoint.run();
      BigInteger value;
      if (n < direct) {
        value = logarithmicDerivative[n];
        for (int i = 0; i < logs.length; i++) {
          BigInteger power = BigInteger.valueOf(removedPrimes[i]).pow(n);
          value = value.subtract(logs[i].divide(power.subtract(BigInteger.ONE)));
        }
      } else {
        value = BigInteger.ZERO;
        final long first =
            removedPrimes.length == 0 ? 2 : removedPrimes[removedPrimes.length - 1] + 1;
        for (long p = first; p <= MAX_DIRECT_PRIME; p++) {
          BigInteger power = BigInteger.valueOf(p).pow(n);
          if (power.compareTo(one) > 0) {
            break;
          }
          if (isPrime(p)) {
            value = value.add(log(p, bits).divide(power.subtract(BigInteger.ONE)));
          }
        }
      }
      sum = sum.add(v[n].multiply(apfloat(value, bits, precision + 5L)));
    }
    return sum;
  }

  /**
   * <code>-Zeta'(n)/Zeta(n)</code> for <code>2 &lt;= n &lt;= last</code> with <code>bits</code>
   * binary digits after the point. The alternating series of <code>eta(n) ==
   * (1-2^(1-n))*Zeta(n)</code> and its derivative are accelerated with the Chebyshev polynomials,
   * which divides the error by <code>3+Sqrt(8)</code> with each term. The terms of the next
   * <code>n</code> are those of the one before, divided by a small integer.
   */
  private static BigInteger[] alternatingSeries(int last, int bits, Runnable checkpoint) {
    final BigInteger[] result = new BigInteger[Math.max(last, 1) + 1];
    if (last < 2) {
      return result;
    }
    final int working = bits + 16;
    final int terms = (int) Math.ceil(working * Math.log(2.0) / Math.log(3.0 + Math.sqrt(8.0))) + 3;
    // d == ((3+Sqrt(8))^terms + (3-Sqrt(8))^terms)/2
    BigInteger d0 = BigInteger.ONE;
    BigInteger d = BigInteger.valueOf(3);
    for (int i = 1; i < terms; i++) {
      BigInteger next = d.multiply(BigInteger.valueOf(6)).subtract(d0);
      d0 = d;
      d = next;
    }
    final BigInteger[] term = new BigInteger[terms];
    final BigInteger[] logTerm = new BigInteger[terms];
    BigInteger b = BigInteger.ONE.negate();
    BigInteger c = d.negate();
    for (int k = 0; k < terms; k++) {
      checkpoint.run();
      c = b.subtract(c);
      term[k] = c.shiftLeft(working).divide(d);
      logTerm[k] = k == 0 ? BigInteger.ZERO
          : term[k].multiply(log(k + 1L, working)).shiftRight(working);
      b = b.multiply(BigInteger.valueOf(2L * (k + terms) * (k - terms)))
          .divide(BigInteger.valueOf((2L * k + 1L) * (k + 1L)));
    }
    final BigInteger log2 = log(2, working);
    for (int n = 1; n <= last; n++) {
      checkpoint.run();
      BigInteger eta = BigInteger.ZERO;
      BigInteger derivative = BigInteger.ZERO;
      for (int k = 0; k < terms; k++) {
        final BigInteger divisor = BigInteger.valueOf(k + 1L);
        term[k] = term[k].divide(divisor);
        logTerm[k] = logTerm[k].divide(divisor);
        eta = eta.add(term[k]);
        derivative = derivative.add(logTerm[k]);
      }
      if (n >= 2) {
        // -eta'(n)/eta(n) + Log(2)/(2^(n-1)-1)
        result[n] = derivative.shiftLeft(working).divide(eta)
            .add(log2.divide(BigInteger.ONE.shiftLeft(n - 1).subtract(BigInteger.ONE)))
            .shiftRight(working - bits);
      }
    }
    return result;
  }

  /** <code>Log(m)*2^bits</code>, rounded down. */
  private static BigInteger log(long m, int bits) {
    final long precision = (long) Math.ceil((bits + 8) * Math.log10(2.0)) + 5L;
    final Apfloat log =
        ApfloatFastExpLog.log(new Apfloat(m, precision), precision).real();
    return log.multiply(new Apfloat(BigInteger.ONE.shiftLeft(bits), precision)).truncate()
        .toBigInteger();
  }

  private static Apfloat apfloat(BigInteger value, int bits, long precision) {
    if (value.signum() == 0) {
      return Apfloat.ZERO;
    }
    return new Apfloat(value, precision + 5L)
        .divide(ApfloatMath.pow(new Apfloat(2, precision + 5L), bits));
  }

  private static boolean isPrime(long p) {
    for (long d = 2; d * d <= p; d++) {
      if (p % d == 0) {
        return false;
      }
    }
    return p > 1;
  }
}
