/*
 * Copyright 2022 Sander Verdonschot <sander.verdonschot at gmail.com>.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */

package io.github.mangara.diophantine.quadratic;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import edu.jas.kern.PreemptingException;

/**
 * A solver for unary quadratic congruences a x^2 + b x + c = 0 (mod n) , where n > 1.
 */
public class UnaryCongruenceSolver {

  /**
   * Solves the quadratic congruence a x^2 + b x + c = 0 (mod n) given that n > 1.
   * 
   * @param a
   * @param b
   * @param c
   * @param n
   * @return all integer solutions {@literal 0 <= x < n} to a x^2 + b x + c = 0 (mod n)
   */
  public static List<BigInteger> solve(long a, long b, long c, long n) {
    return solve(BigInteger.valueOf(a), BigInteger.valueOf(b), BigInteger.valueOf(c),
        BigInteger.valueOf(n));
  }

  /**
   * Solves the quadratic congruence a x^2 + b x + c = 0 (mod n) given that n > 1.
   * 
   * @param a
   * @param b
   * @param c
   * @param n
   * @return all integer solutions {@literal 0 <= x < n} to a x^2 + b x + c = 0 (mod n)
   */
  public static List<BigInteger> solve(BigInteger a, BigInteger b, BigInteger c, BigInteger n) {
    if (n.signum() <= 0) {
      throw new IllegalArgumentException("n too small");
    }
    if (n.equals(BigInteger.ONE)) {
      return Collections.singletonList(BigInteger.ZERO);
    }

    if (a.signum() == 0) {
      return solveLinear(b, c, n);
    }
    if (a.signum() < 0) {
      a = a.negate();
      b = b.negate();
      c = c.negate();
    }

    return solveByFactorization(a, b, c, n);
  }

  // Solves b x + c = 0 (mod n)
  // Pre: n > 1
  private static List<BigInteger> solveLinear(BigInteger b, BigInteger c, BigInteger n) {
    if (b.mod(n).signum() == 0) {
      if (c.mod(n).signum() == 0) {
        if (n.compareTo(MAX_SOLUTIONS) > 0) {
          throw new ArithmeticException("UnaryCongruenceSolver: too many solutions modulo " + n);
        }
        List<BigInteger> solutions = new ArrayList<>();

        for (BigInteger i = BigInteger.ZERO; i.compareTo(n) < 0; i = i.add(BigInteger.ONE)) {
          solutions.add(i);
        }

        return solutions;
      } else {
        return Collections.emptyList();
      }
    }
    // b x == -c (mod n) has g = gcd(b, n) solutions if g divides c
    BigInteger g = b.gcd(n);
    if (c.mod(g).signum() != 0) {
      return Collections.emptyList();
    }
    if (g.compareTo(MAX_SOLUTIONS) > 0) {
      throw new ArithmeticException("UnaryCongruenceSolver: too many solutions modulo " + n);
    }
    BigInteger m = n.divide(g);
    BigInteger x0 = m.equals(BigInteger.ONE) ? BigInteger.ZERO
        : c.negate().divide(g).multiply(b.divide(g).modInverse(m)).mod(m);
    List<BigInteger> solutions = new ArrayList<>();
    for (BigInteger x = x0; x.compareTo(n) < 0; x = x.add(m)) {
      solutions.add(x);
    }
    return solutions;
  }

  /** The largest number of solutions of a congruence. */
  private static final BigInteger MAX_SOLUTIONS = BigInteger.valueOf(1L << 20);

  /** The largest prime whose residues are tested one by one. */
  private static final BigInteger MAX_BRUTE_FORCE_PRIME = BigInteger.valueOf(1L << 16);

  /** The trial divisors of the modulus, before Pollard's rho method. */
  private static final int MAX_TRIAL_DIVISOR = 1 << 16;

  /** The iterations of one run of Pollard's rho method. */
  private static final long MAX_RHO_ITERATIONS = 1L << 18;

  /**
   * Solves a x^2 + b x + c = 0 (mod n) modulo every prime power of n, by the roots modulo the
   * prime which are lifted digit by digit, and combines the solutions with the Chinese remainder
   * theorem.
   */
  private static List<BigInteger> solveByFactorization(BigInteger a, BigInteger b, BigInteger c,
      BigInteger n) {
    List<BigInteger> primes = new ArrayList<>();
    factor(n, primes);
    Collections.sort(primes);
    List<BigInteger> solutions = Collections.singletonList(BigInteger.ZERO);
    BigInteger modulus = BigInteger.ONE;
    int i = 0;
    while (i < primes.size()) {
      BigInteger p = primes.get(i);
      int k = 0;
      while (i < primes.size() && primes.get(i).equals(p)) {
        k++;
        i++;
      }
      List<BigInteger> local = solvePrimePower(a, b, c, p, k);
      if (local.isEmpty()) {
        return Collections.emptyList();
      }
      BigInteger q = p.pow(k);
      if (BigInteger.valueOf(solutions.size()).multiply(BigInteger.valueOf(local.size()))
          .compareTo(MAX_SOLUTIONS) > 0) {
        throw new ArithmeticException("UnaryCongruenceSolver: too many solutions modulo " + n);
      }
      // x == s (mod modulus), x == r (mod q)
      BigInteger inverse = modulus.modInverse(q);
      BigInteger combinedModulus = modulus.multiply(q);
      List<BigInteger> combined = new ArrayList<>(solutions.size() * local.size());
      for (BigInteger s : solutions) {
        for (BigInteger r : local) {
          BigInteger t = r.subtract(s).multiply(inverse).mod(q);
          combined.add(s.add(modulus.multiply(t)).mod(combinedModulus));
        }
      }
      solutions = combined;
      modulus = combinedModulus;
    }
    List<BigInteger> result = new ArrayList<>(solutions);
    Collections.sort(result);
    return result;
  }

  /** The solutions modulo p^k. */
  private static List<BigInteger> solvePrimePower(BigInteger a, BigInteger b, BigInteger c,
      BigInteger p, int k) {
    List<BigInteger> roots = solvePrime(a, b, c, p);
    BigInteger pj = p;
    for (int j = 1; j < k; j++) {
      // f(r + t*p^j) == f(r) + t*p^j*f'(r) (mod p^(j+1)) for j >= 1
      BigInteger next = pj.multiply(p);
      List<BigInteger> lifted = new ArrayList<>();
      for (BigInteger r : roots) {
        BigInteger value = evaluate(a, b, c, r, next);
        BigInteger derivative = a.shiftLeft(1).multiply(r).add(b).mod(p);
        if (derivative.signum() != 0) {
          // the single lift t == -f(r)/p^j * f'(r)^-1 (mod p)
          BigInteger t = value.divide(pj).negate().multiply(derivative.modInverse(p)).mod(p);
          lifted.add(r.add(t.multiply(pj)));
        } else if (value.signum() == 0) {
          // every lift is a root
          if (BigInteger.valueOf(lifted.size()).add(p).compareTo(MAX_SOLUTIONS) > 0) {
            throw new ArithmeticException(
                "UnaryCongruenceSolver: too many solutions modulo " + next);
          }
          for (BigInteger t = BigInteger.ZERO; t.compareTo(p) < 0; t = t.add(BigInteger.ONE)) {
            lifted.add(r.add(t.multiply(pj)));
          }
        }
      }
      roots = lifted;
      pj = next;
    }
    return roots;
  }

  /** The roots modulo the prime p. */
  private static List<BigInteger> solvePrime(BigInteger a, BigInteger b, BigInteger c,
      BigInteger p) {
    BigInteger am = a.mod(p);
    BigInteger bm = b.mod(p);
    BigInteger cm = c.mod(p);
    if (p.compareTo(MAX_BRUTE_FORCE_PRIME) <= 0) {
      List<BigInteger> result = new ArrayList<>();
      for (BigInteger x = BigInteger.ZERO; x.compareTo(p) < 0; x = x.add(BigInteger.ONE)) {
        if (evaluate(am, bm, cm, x, p).signum() == 0) {
          result.add(x);
        }
      }
      return result;
    }
    if (am.signum() == 0) {
      return solveLinear(bm, cm, p);
    }
    // p is odd: x == (-b +- Sqrt(b^2-4ac)) / (2a)
    BigInteger discriminant = bm.multiply(bm).subtract(am.multiply(cm).shiftLeft(2)).mod(p);
    BigInteger inverse = am.shiftLeft(1).modInverse(p);
    if (discriminant.signum() == 0) {
      return Collections.singletonList(bm.negate().multiply(inverse).mod(p));
    }
    BigInteger root = squareRoot(discriminant, p);
    if (root == null) {
      return Collections.emptyList();
    }
    BigInteger x1 = bm.negate().add(root).multiply(inverse).mod(p);
    BigInteger x2 = bm.negate().subtract(root).multiply(inverse).mod(p);
    List<BigInteger> result = new ArrayList<>();
    result.add(x1.min(x2));
    result.add(x1.max(x2));
    return result;
  }

  /** A square root of d modulo the odd prime p by Tonelli-Shanks, or null if d isn't a square. */
  private static BigInteger squareRoot(BigInteger d, BigInteger p) {
    BigInteger exponent = p.subtract(BigInteger.ONE).shiftRight(1);
    if (!d.modPow(exponent, p).equals(BigInteger.ONE)) {
      return null;
    }
    BigInteger q = p.subtract(BigInteger.ONE);
    int s = q.getLowestSetBit();
    q = q.shiftRight(s);
    BigInteger z = BigInteger.TWO;
    while (z.modPow(exponent, p).equals(BigInteger.ONE)) {
      z = z.add(BigInteger.ONE);
    }
    BigInteger m = BigInteger.valueOf(s);
    BigInteger cc = z.modPow(q, p);
    BigInteger t = d.modPow(q, p);
    BigInteger r = d.modPow(q.add(BigInteger.ONE).shiftRight(1), p);
    while (!t.equals(BigInteger.ONE)) {
      int i = 0;
      BigInteger t2 = t;
      while (!t2.equals(BigInteger.ONE)) {
        t2 = t2.multiply(t2).mod(p);
        i++;
      }
      BigInteger bb = cc.modPow(BigInteger.ONE.shiftLeft(m.intValue() - i - 1), p);
      m = BigInteger.valueOf(i);
      cc = bb.multiply(bb).mod(p);
      t = t.multiply(cc).mod(p);
      r = r.multiply(bb).mod(p);
    }
    return r;
  }

  private static BigInteger evaluate(BigInteger a, BigInteger b, BigInteger c, BigInteger x,
      BigInteger n) {
    return a.multiply(x).add(b).multiply(x).add(c).mod(n);
  }

  /** Adds the prime factors of n > 0 with their multiplicity to primes. */
  private static void factor(BigInteger n, List<BigInteger> primes) {
    for (int d = 2; d <= MAX_TRIAL_DIVISOR && n.compareTo(BigInteger.ONE) > 0; d++) {
      BigInteger divisor = BigInteger.valueOf(d);
      while (n.mod(divisor).signum() == 0) {
        primes.add(divisor);
        n = n.divide(divisor);
      }
      if (n.compareTo(divisor.multiply(divisor)) < 0 && n.compareTo(BigInteger.ONE) > 0) {
        primes.add(n);
        return;
      }
    }
    splitLarge(n, primes);
  }

  private static void splitLarge(BigInteger n, List<BigInteger> primes) {
    if (n.equals(BigInteger.ONE)) {
      return;
    }
    if (n.isProbablePrime(40)) {
      primes.add(n);
      return;
    }
    BigInteger d = rho(n);
    splitLarge(d, primes);
    splitLarge(n.divide(d), primes);
  }

  /**
   * A non-trivial divisor of the composite n by Pollard's rho method with Floyd's cycle detection.
   * The loop tests the interrupt flag, so that a time limit stops it; the flag is left set.
   *
   * @throws PreemptingException if the current thread has been interrupted
   */
  private static BigInteger rho(BigInteger n) {
    for (int seed = 1; seed <= 4; seed++) {
      BigInteger constant = BigInteger.valueOf(seed);
      BigInteger x = BigInteger.TWO;
      BigInteger y = x;
      BigInteger d = BigInteger.ONE;
      for (long i = 0; i < MAX_RHO_ITERATIONS && d.equals(BigInteger.ONE); i++) {
        x = x.multiply(x).add(constant).mod(n);
        y = y.multiply(y).add(constant).mod(n);
        y = y.multiply(y).add(constant).mod(n);
        d = x.subtract(y).gcd(n);
        if ((i & 1023L) == 1023L && Thread.currentThread().isInterrupted()) {
          throw new PreemptingException("UnaryCongruenceSolver interrupted");
        }
      }
      if (!d.equals(BigInteger.ONE) && !d.equals(n)) {
        return d;
      }
    }
    throw new ArithmeticException("UnaryCongruenceSolver: modulus not factored: " + n);
  }
}
