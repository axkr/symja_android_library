package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

public class SumTest extends ExprEvaluatorTestCase {

  @Test
  public void testSum001() {
    check("Sum(r^k,{k,0,n-1})", //
        "(-1+r^n)/(-1+r)");

    check("Sum(r^(i+m),{i,0,n})", //
        "(r^m*(-1+r^(1+n)))/(-1+r)");
    check("Sum(r^(i-1/2),{i,0,n})", //
        "(-1+r^(1+n))/((-1+r)*Sqrt(r))");

    check("Sum(k^2,k)", //
        "1/3*(k/2-3/2*k^2+k^3)");
    check("Sum(k^3,{k,1,n})//Together", //
        "1/4*(n^2+2*n^3+n^4)");
    check("Sum(k,k)", //
        "1/2*(-k+k^2)");
    check("Sum(k*(-1+k),k)", //
        "1/2*(k-k^2)+1/3*(k/2-3/2*k^2+k^3)");
    check("Sum(k*(-1+k)*(-2+k)*(-3+k),k)", //
        "-3*(-k+k^2)+11/3*(k/2-3/2*k^2+k^3)+3/2*(-k^2+2*k^3-k^4)+1/5*(-k/6+5/3*k^3-5/2*k^\n"
            + "4+k^5)");

    check("Sum((1-n)^k,{k,0,Infinity})", //
        "1/n");
    // Faulhabers Formula
    check("Sum(k^n, {k, 0, m})", //
        "0^n+HarmonicNumber(m,-n)");
    check("Sum(i, {i, 1, 1000000000}) ", //
        "500000000500000000");
    // Leibnitz formula
    check("Sum( ((-1)^k*(2*k + 1))^(-1), {k, 1, Infinity}) ", //
        "1/4*(-4+Pi)");
    check("Sum(b ^ i, {i, 0, k})", //
        "(-1+b^(1+k))/(-1+b)");
    check("Sum(a * b ^ i, {i, 0, k})", //
        "(a*(-1+b^(1+k)))/(-1+b)");
    check("Sum(a * b ^ i, {i, 1, k})", //
        "(a*b*(-1+b^k))/(-1+b)");
    // message Sum: Raw object 0 cannot be used as an iterator.
    check("Sum(101,{0,0,0})", //
        "Sum(101,{0,0,0})");

    check("Sum(z^k/k^n, {k, 1, Infinity})", //
        "PolyLog(n,z)");
    check("Sum(101,{x,0,0})", //
        "101");
    check("Sum(101,{-2})", //
        "0");
  }

  @Test
  public void testSum002() {
    check("Sum(1/(E*x!),{x,4,Infinity})", //
        "(-8/3+E)/E");
    check("Sum(1/(E*x!),{x,0,Infinity})", //
        "1");
    check("Sum((-1)^i*x^(2*i+1)/(2*i+1)!, {i,0,Infinity})", //
        "Sin(x)");
    check("Sum((-1)^i*x^(2*i)/(2*i)!, {i,0,Infinity})", //
        "Cos(x)");
    check("Sum(1/(i^d),{i,1,Infinity})", //
        "Zeta(d)");
    check("Sum(1/(i^(-d)),{i,1,Infinity})", //
        "Zeta(-d)");
    check("Sum(x^(2*i+1)/(2*i+1)!,{i,0,Infinity})", //
        "Sinh(x)");
    check("Sum(x^(2*i)/(2*i)!,{i,0,Infinity})", //
        "Cosh(x)");
    check("Sum(1/(i!),{i,0,Infinity})", //
        "E");
    check("Sum(a/(i!),{i,0,Infinity})", //
        "a*E");
    check("Sum(x^i/(i!),{i,0,Infinity})", //
        "E^x");
  }

  @Test
  public void testSum003() {
    check("Sum(1/Binomial(2*i,i), {i,1,Infinity})", //
        "1/27*(9+2*Sqrt(3)*Pi)");
    check("Sum(1/(i*Binomial(2*i,i)), {i,1,Infinity})", //
        "Pi/(3*Sqrt(3))");
    check("Sum(1/(i^2*Binomial(2*i,i)), {i,1,Infinity})", //
        "Pi^2/18");
    check("Sum((-1)^(i-1)/i, {i,1,Infinity})", //
        "Log(2)");

    check("Sum(i^a, {i,0,n})", //
        "0^a+HarmonicNumber(n,-a)");
  }

  @Test
  public void testSumOfMaxAndMinOfLists() {
    // Max and Min of a list or of a call which gives a list stay together with their argument
    check("Sum(Max({k, 2}), {k, 0, 4})", //
        "13");
    check("Sum(Min({k^2, 5}), {k, 1, 3})", //
        "10");
    check("Sum(Max(FoldList(Plus, 0, {k, -2, 1})), {k, 1, 3})", //
        "6");
    check("Sum(Max(Map((# - k)&, {1, 4})), {k, 0, 2})", //
        "9");
    check("Sum(Max(k, 1), {k, 0, 2})", //
        "4");
  }

  @Test
  public void testSumEvaluatesIteratorBoundsFirst() {
    // the summand is evaluated term by term once the bound is known to be a number
    check("Sum(k*Coefficient(4*y^3 + y^2 + 7*y, y, k), {k, 1, Exponent(4*y^3 + y^2 + 7*y, y)})", //
        "21");
    check("Function(q, Sum(j*Coefficient(q, z, j), {j, 1, Exponent(q, z)}))[z^4 - 2*z]", //
        "2");
    // the list of values of the iterator is evaluated first
    check("lst(n_) := Table(Range(k), {k, n}); Sum((-1)^Length(s), {s, lst(5)})", //
        "-1");
    check("Sum(Length(s)*a, {s, ConstantArray({1, 2}, 3)})", //
        "6*a");
    // a bound with an outer iterator variable stays symbolic until that variable has a value
    check("Sum(Length(Range(j)), {i, 1, 3}, {j, 1, i})", //
        "10");
    // the global value of an outer iterator variable doesn't leak into an inner bound
    check("ib1 = 10; mb1 := ib1; Sum(1, {ib1, 1, 3}, {j, 1, mb1})", //
        "6");
    check("ib2 = 7; hb2() := 2*ib2; Sum(j, {ib2, 1, 2}, {j, 1, hb2()})", //
        "13");
  }

  /**
   * An iterator is a list, <code>{i, imax}</code> or <code>{i, imin, imax}</code>, or the bare
   * symbol of an indefinite sum. A number is neither.
   *
   * <p>
   * Sum inherits its unrolling from Table, where a count <em>is</em> a valid specification -
   * <code>Table[x, 3]</code> is <code>{x, x, x}</code> - so <code>Sum(x, 3)</code> answered
   * <code>3*x</code>. Accepting it also let a first argument of <code>Times()</code> reach the rule
   * index with no factors at all, which no bucket describes, and the index answered an array index
   * of <code>-1</code>.
   */
  @Test
  public void testSumIteratorMustBeListOrSymbol() {
    check("Sum(x,3)", "Sum(x,3)");
    check("Sum(1,2)", "Sum(1,2)");
    check("Sum(Times(),2)", "Sum(Times(),2)");
    check("Product(x,3)", "Product(x,3)");
    check("Product(Times(),2)", "Product(Times(),2)");
    // the indefinite forms take a bare symbol and still work
    check("Sum(k^2,k)", "1/3*(k/2-3/2*k^2+k^3)");
    check("Sum(a^i,i)", "a^i/(-1+a)");
    // and the ordinary iterators are untouched
    check("Sum(i,{i,1,10})", "55");
    check("Sum(x,{i,1,3})", "3*x");
    check("Product(i,{i,1,5})", "120");
    check("Product(x,{i,1,3})", "x^3");
  }

  @Test
  public void testSum004() {
    // a number is not an iterator, so this is left alone rather than wrapped in Hold, which was
    // Symja's way of saying it declined to unroll something this large.
    check("Sum(10007,2147483647)", //
        "Sum(10007,2147483647)");
    check("Sum(1.5708,{i,1,10},{1->0})", //
        "Sum(1.5708,{i,1,10},{1->0})");
    check("Sum(i^2,x)", //
        "i^2*x");
    check("Sum(i^2,Indeterminate)", //
        "Sum(i^2,Indeterminate)");
    check("Sum(f(x), {k,n, n-1})", //
        "0");
    check("Sum(f(x), {k,3, 1/2})", //
        "0");

    check("Sum(a^i,{i,0,n})", //
        "(-1+a^(1+n))/(-1+a)");
    check("Sum((b+i*d)*a^i, {i,0,n})", //
        "((-1+a^(1+n))*b)/(-1+a)+(d*(a+a^(1+n)*(-1-n+a*n)))/(1-a)^2");

    check("Sum(i*a^i, {i,0,n})", //
        "(a+a^(1+n)*(-1-n+a*n))/(1-a)^2");
    check("Sum(i*a^i, {i,1,n})", //
        "(a+a^(1+n)*(-1-n+a*n))/(1-a)^2");

    check("Sum(a^i, {i,0,n})", //
        "(-1+a^(1+n))/(-1+a)");
    check("Sum((3/7)^i, {i,1,n})", //
        "3/4*(1-(3/7)^n)");
    check("Sum((3/7)^i, {i,0,n})", //
        "7/4*(1-(3/7)^(1+n))");

    // prints RecursionLimitExeceeded
    // disabled because github action stack overflows here
    // check(
    // "Sum(f(x), {x, x, x+1})", //
    // "Sum(f(x),{x,x,x+1})");

    check("Sum(f(x), {x, x, x})", //
        "f(x)");
    check("Sum(f(x), {x, a, a+1})", //
        "f(a)+f(1+a)");
  }

  @Test
  public void testSum005() {
    check("Sum(Boole(x>0), {x,{1,2,3,-2,4,5}})", //
        "5");
    check("Sum(0, {k, a, Infinity})", //
        "0");
    check("Sum(1, {k, a, Infinity})", //
        "Infinity");
    check("Sum(-2, {k, a, Infinity})", //
        "-Infinity");
    check("Sum(42, {k, a, Infinity})", //
        "Infinity");

    // {k,a,n} assumes a<=k<=n
    check("Sum(2, {k, a, n})", //
        "2*(1-a+n)");

    check("Sum(i, {i, 5, 10})", //
        "45");
    check("Sum(i, {i, 0, 30000})", //
        "450015000");
    check("Sum(i, {i, 0, n})", //
        "1/2*n*(1+n)");
    check("Sum(i, {i, 3, n})", //
        "1/2*(-2+n)*(3+n)");
    check("Sum(a + b, {a, 0, 2}, {b, 0, 3})", //
        "30");
    check("Sum(a, {a, {b, c, d, e}})", //
        "b+c+d+e");
    check("Sum(a*f, {a, {b, c, d, e}}, {f, {g, h}})", //
        "b*g+c*g+d*g+e*g+b*h+c*h+d*h+e*h");

    check("Sum(f(k,j),{k,0,-1+2}, {j,0,-1+k})", //
        "f(1,0)");
    check("Sum(k, {k, 1, n})", //
        "1/2*n*(1+n)");
    check("Sum(k, {k, 1, 10})", //
        "55");
    check("Sum(g(i),{i,10,2})", //
        "0");
  }

  @Test
  public void testSum006() {
    check("Sum(i0, {i0, 1, n0})", //
        "1/2*n0*(1+n0)");
    check("Sum(c, {i, 1, j}, {j, 1, 2})", //
        "2*c*j");

    check("Table(f(k,j), {k,0,-1+3},{j,0,-1+k})", "{{},{f(1,0)},{f(2,0),f(2,1)}}");
    check("Sum(f(k,j),{k,0,-1+2}, {j,0,-1+k})", //
        "f(1,0)");
    check("Sum(f(i,j), {i, 1, 2}, {j, 1, 3})", //
        "f(1,1)+f(1,2)+f(1,3)+f(2,1)+f(2,2)+f(2,3)");
    check("Sum(f(k,j), {k,0,-1+2},{j,0,-1+k})", //
        "f(1,0)");
    check(
        "Sum(((-1)^k*Binomial(-1+2,k)*2^((-1)*2*k+2)*Binomial(2*k,j)*Sin(1/2*2*Pi+2*(-j+k)*#1))/((\n"
            + "1+k)*Cos(#1)^(2+2*k)*(-j+k)^(1-2)),{k,0,-1+2},{j,0,-1+k})",
        "1/2*Sec(#1)^4*Sin(2*#1)");
    check("Sum(j+k, {k,0,-1+2},{j,0,-1+k})", "1");
    check("Sum(k, {k, 1, 10})", //
        "55");
    check("Sum(i * j, {i, 1, 10}, {j, 1, 10})", //
        "3025");
    check("Sum(k, {k, 1, n})", //
        "1/2*n*(1+n)");
    check("Sum(k, {k, n, 2*n})", //
        "3/2*n*(1+n)");
    check("Sum(k, {k, 2, 2})", //
        "2");
    check("Sum(k, {k, 2, 3})", //
        "5");
    check("Sum(k, {k, I, I + 1})", //
        "1+I*2");
    check("Sum(1 / k ^ 2, {k, 1, n})", //
        "HarmonicNumber(n,2)");
    check("Sum(x ^ 2, {x, 1, y})", //
        "1/6*y*(1+y)*(1+2*y)");
    check("Simplify(Sum(x ^ 2, {x, 1, y}) - y * (y + 1) * (2 * y + 1) / 6)", //
        "0");
    check("Sum( 2 ^ (-i), {i, 1, Infinity})", //
        "1");
    check("Sum( (1/2) ^ i, {i, 1, Infinity})", //
        "1");
    check("Sum(1 / k ^ 2, {k, 1, Infinity}) ", //
        "Pi^2/6");
    check("Sum(i / Log(i), {i, 1, Infinity})", //
        "Sum(i/Log(i),{i,1,Infinity})");
    // returns the unevaluated sum with its evaluated arguments
    check("Sum(Cos(Pi*i), {i, 1, Infinity})", //
        "Sum(Cos(i*Pi),{i,1,Infinity})");
    check("Sum(x^k*Sum(y^l,{l,0,4}),{k,0,4})", //
        "1+y+y^2+y^3+y^4+x*(1+y+y^2+y^3+y^4)+x^2*(1+y+y^2+y^3+y^4)+x^3*(1+y+y^2+y^3+y^4)+x^\n"
            + "4*(1+y+y^2+y^3+y^4)");
  }

  @Test
  public void testSum007() {
    check("Subfactorial(-1) // N", //
        "-0.697175+I*(-1.15573)");

    check("Sum(2^(-i), {i, 1, Infinity})", //
        "1");
    check("Sum((-3)^(-i), {i, 1, Infinity})", //
        "-1/4");

    check("Sum(k, {k, Range(5)})", //
        "15");
    check("Sum(i^2 - i + 10 ,{i,1,10})", //
        "430");
    check("Sum(i!,{i,3,n})", //
        "-4-Subfactorial(-1)-(-1)^n*Gamma(2+n)*Subfactorial(-2-n)");
    check("Sum(i!,{i,1,n})", //
        "-1-Subfactorial(-1)-(-1)^n*Gamma(2+n)*Subfactorial(-2-n)");

    check("Sum(g(i),{i,10,2})", //
        "0");
    check("Sum(0.5^i,{i,1,Infinity})", //
        "1.0");

    check("Sum((1/2)^i,{i,0,1})", //
        "3/2");
    check("Sum((1/2)^i,{i,0,Infinity})", //
        "2");
    check("Sum((1/2)^i,{i,1,Infinity})", //
        "1");
    check("Sum((1/2)^i,{i,3,Infinity})", //
        "1/4");

    check("Sum(a^i,{i,0,1})", //
        "1+a");
    check("Sum(a^i,{i,0,Infinity})", //
        "1/(1-a)");
    check("Sum(a^i,{i,1,Infinity})", //
        "-a/(-1+a)");
    check("Sum(a^i,{i,3,Infinity})", //
        "-a^3/(-1+a)");

    check("Sum(0,{i,-4,Infinity})", //
        "0");
    check("Sum((-2)^i,{i,0,Infinity})", //
        "Sum((-2)^i,{i,0,Infinity})");
    check("Sum(42^i,{i,0,Infinity})", //
        "Sum(42^i,{i,0,Infinity})");

    check("Sum(i^k,{i,1,n})", //
        "HarmonicNumber(n,-k)");
    check("Sum(i^5,{i,1,n})", //
        "1/12*n^2*(1+n)^2*(-1+2*n+2*n^2)");
    check("Sum(f(i,1),{i,{a,b}})", //
        "f(a,1)+f(b,1)");

    check("Sum(-(-c*j+c),{j,i+1,n})", //
        "c*(i-n)+1/2*c*(-i+n)*(1+i+n)");

    check("Sum(c*(i-j+1), {j,i+1,n}, {i,1,n})", //
        "3/2*c*n*(-i+n)+1/2*c*n^2*(-i+n)+1/2*c*(i-n)*n*(1+i+n)");
    check("Simplify(c*n*(-i+n)+1/2*c*(i-n)*n*(1+i+n)+c*(1/2*n*(-i+n)+1/2*(-i+n)*n^2))", //
        "1/2*c*(-2+i)*(i-n)*n");

    check("Sum(c*(n-1), {j,i,n-1})", //
        "c*(i-n)+c*n*(-i+n)");
    check("Sum(c, {j,i,n-1}, {i,1,n-1})", //
        "c*(i-n)+c*n*(-i+n)");
    check("Sum(1,{k,j+i,n})", //
        "1-i-j+n");
    check("Sum(k,{k,1,n+1})", //
        "1/2*(-2-n+(2+n)^2)");//
    check("Sum(i^(1/2), {i, 1, n} )", //
        "HarmonicNumber(n,-1/2)");
    check("Sum(1/i, {i, 1, n} )", //
        "HarmonicNumber(n)");
    check("Sum(i^(-3), {i, 1, n} )", //
        "HarmonicNumber(n,3)");
  }

  @Test
  public void testSum008() {
    check("1/3*(-3/2*(2+n)^2+(2+n)^3+1/2*(2+n))", //
        "1/3*(1/2*(2+n)-3/2*(2+n)^2+(2+n)^3)");

    check("Sum(Ceiling(Log(i)),{i,1,n})", //
        "(-E^Floor(Log(n))+n)*Ceiling(Log(n))+(1+E^(1+Floor(Log(n)))*Floor(Log(n))-E^Floor(Log(n))*(\n"
            + "1+Floor(Log(n))))/(-1+E)");
    check("Sum(Ceiling(Log(a,i)),{i,1,n})", //
        "(-a^Floor(Log(n)/Log(a))+n)*Ceiling(Log(n)/Log(a))+(1+a^(1+Floor(Log(n)/Log(a)))*Floor(Log(n)/Log(a))-a^Floor(Log(n)/Log(a))*(\n"
            + "1+Floor(Log(n)/Log(a))))/(-1+a)");
    check("Sum(i*1/2*i,{i,1,n})", //
        "1/12*n*(1+n)*(1+2*n)");
    check("Sum(k * k,{k,1,n+1})", //
        "1/3*(1/2*(2+n)-3/2*(2+n)^2+(2+n)^3)");
    check("Sum(k,{k,4,2})", //
        "0");
    check("Sum(k,{k,a,b})", //
        "1/2*(1-a+b)*(a+b)");
    check("Sum(c, {k, 1, Infinity} )", //
        "Sum(c,{k,1,Infinity})");
    check("Sum(k,{k,1,n+1})", //
        "1/2*(-2-n+(2+n)^2)");
    check("Sum(f(i,1),{i,{a,b}})", //
        "f(a,1)+f(b,1)");
    check("Sum(f(i, j), {i, {a, b}}, {j, 1, 2})", //
        "f(a,1)+f(a,2)+f(b,1)+f(b,2)");
  }

  @Test
  public void testSum009() {
    check("Sum(4*i^2, {i, 0, n})", //
        "2/3*n*(1+n)*(1+2*n)");

    check("Sum(c, {i, 1, j}, {j, 1, 2})", //
        "2*c*j");

    check("Sum(c, {k, -Infinity, 10} )", //
        "Sum(c,{k,-Infinity,10})");

    check("Sum(c+k, {k, 1, m} )", //
        "c*m+1/2*m*(1+m)");
    check("Sum(c, {k, l, m} )", //
        "c*(1-l+m)");
    check("Sum(c, {k, 1, m} )", //
        "c*m");
    check("Sum(a, {k, j, n} )", //
        "a*(1-j+n)");
    check("Sum(c, {i0, 1, n0} )", //
        "c*n0");
    check("Sum(c, {i0, 0, n0} )", //
        "c*(1+n0)");
    check("Sum(c*n0, {i0, 1, n0} )", //
        "c*n0^2");
    check("Sum(c*n0, {i0, 0, n0} )", //
        "c*n0*(1+n0)");

    check("Sum(c, {i0, 1, n0}, {j0, 1, n0})", //
        "c*n0^2");
    check("Sum(i0, {i0, 0, n0})", //
        "1/2*n0*(1+n0)");
    check("Sum(i^2, {i, 1, n})", //
        "1/6*n*(1+n)*(1+2*n)");
    check("Sum(4*i^2, {i, 0, n})", //
        "2/3*n*(1+n)*(1+2*n)");
    check("Sum(i0^3, {i0, 0, n0})", //
        "1/4*n0^2*(1+n0)^2");
    check("Sum(i0^3+p^2, {i0, 0, n0})", //
        "1/4*n0^2*(1+n0)^2+(1+n0)*p^2");
    check("Sum(Binomial(n0,i0), {i0, 0, n0})", //
        "2^n0");
    check("sum(i0*binomial(n0,i0), {i0, 0, n0})", //
        "n0/2^(1-n0)");
    check("sum(p, {i0, 1, n0})", //
        "n0*p");
    check("sum(p+q, {i0, 1, n0})", //
        "n0*p+n0*q");
    check("sum(p, {i0, 0, n0})", //
        "(1+n0)*p");
    check("sum(4, {i0, 0, n0})", //
        "4*(1+n0)");
    check("sum(lcm(3, k), {k, 100})", //
        "11784");
    check("Sum(sin(x), x)", //
        "-1/2*Cos(1/2-x)*Csc(1/2)");
    check("Sum(x, x)", //
        "1/2*(-x+x^2)");
    check("Sum(x^2, x)", //
        "1/3*(x/2-3/2*x^2+x^3)");
    check("Sum(x^3, x)", //
        "1/4*(x^2-2*x^3+x^4)");
    check("Sum(x^4, x)", //
        "1/5*(-x/6+5/3*x^3-5/2*x^4+x^5)");
    check("Sum(c, {i, 1, n}, {j, 1, n})", //
        "c*n^2");
    check("Sum(c, {i, 1, j}, {j, 1, n})", //
        "c*j*n");
    check("Sum(c, {j, 1, n}, {i, 1, j})", //
        "1/2*c*n*(1+n)");
    check("Sum((i^2 + i)/2, {i,1,n})", //
        "1/4*n*(1+n)+1/12*n*(1+n)*(1+2*n)");
    check("Sum(i*(i + 1)/2, {i,1,n})", //
        "1/4*n*(1+n)+1/12*n*(1+n)*(1+2*n)");
  }

  @Test
  public void testSum010() {
    check("Sum(k^3,{k,a,b})", //
        "1/4*(-a^2+2*a^3-a^4)+1/4*((1+b)^2-2*(1+b)^3+(1+b)^4)");
    check("Sum(k^3,{k,7,7})", //
        "343");
    check("Sum(k^a,{k,j,n})", //
        "HurwitzZeta(-a,j)-HurwitzZeta(-a,1+n)");
    check("-1/4*a^4", //
        "-a^4/4");
  }

  @Test
  public void testSum011() {
    check("Sum(x,{x,10})", //
        "55");
    check("Sum(x,{a,10,z})", //
        "x*(-9+z)");
    check("Sum(x,{x,1,1})", //
        "1");
    check("Sum(x,{x,3,2,-1})", //
        "5");
    check("Sum(x,{x,10,3,-4})", //
        "16");
    // use default value "0" for iterator with invalid range
    check("Sum(x,{x,1,0})", //
        "0");
    check("Sum(x,{x,2,3,-1})", //
        "0");
    // 1*1 + 2*1 + 3*1 + 2*2 + 2*3 + 3*3
    check("Sum(x*y, {x, 1, 3}, {y, 1, x})", //
        "25");
    check("Sum(k+a,{k,1,n})", //
        "a*n+1/2*n*(1+n)");
  }

  @Test
  public void testSumLog() {
    check("Sum(Log(k)/k^4, {k, Infinity})", //
        "-Zeta'(4)");
    check("Sum(Log(k)/k^4, {k, 1,Infinity})", //
        "-Zeta'(4)");
    check("Sum(Log(k)/k^2, {k, Infinity})", //
        "1/6*Pi^2*(-EulerGamma-Log(2)+12*Log(Glaisher)-Log(Pi))");
  }

  @Test
  public void testSumCos() {
    check("Sum(Cos(k*c),{k,0,n})", //
        "Cos(1/2*c*n)*Csc(c/2)*Sin(1/2*c*(1+n))");
    check("Sum(Cos(k*c),{k,1,n})", //
        "-1+Cos(1/2*c*n)*Csc(c/2)*Sin(1/2*c*(1+n))");
    check("Sum(Cos(k),{k,1,n})", //
        "-1+Cos(n/2)*Csc(1/2)*Sin(1/2*(1+n))");
  }

  @Test
  public void testSumSin() {
    check("Sum(Sin(k*c),{k,0,n})", //
        "Csc(c/2)*Sin(1/2*c*n)*Sin(1/2*c*(1+n))");
    check("Sum(Sin(k*c),{k,1,n})", //
        "Csc(c/2)*Sin(1/2*c*n)*Sin(1/2*c*(1+n))");
    check("Sum(Sin(k),{k,1,n})", //
        "Csc(1/2)*Sin(n/2)*Sin(1/2*(1+n))");
  }

  @Test
  public void testSumEuler() {
    check("Sum(a^(k*x),{k,0,n})", //
        "(-1+a^(x+n*x))/(-1+a^x)");
    check("Sum(E^(I*k*x),{k,0,n})", //
        "(-1+E^(I*x+I*n*x))/(-1+E^(I*x))");
    check("Sum(E^(I*k*x),{k,1,n})", //
        "-1+(-1+E^(I*x+I*n*x))/(-1+E^(I*x))");
  }

  @Test
  public void testSumExponential() {
    // Sum(E^k, {k, 1, Infinity})
    check("Sum(E^k, {k, 1, Infinity})", //
        "Sum(E^k,{k,1,Infinity})");

    // Sum(x^k, {k, 0, n})
    check("Sum(x^k, {k, 0, n})", //
        "(-1+x^(1+n))/(-1+x)");

    // Sum(1/2^k, {k, 1, Infinity})
    check("Sum(1/2^k, {k, 1, Infinity})", //
        "1");
  }

  @Test
  public void testSumPolyLogInifinity() {
    // https://www.johndcook.com/blog/2024/08/03/polylog/
    check("Sum(n^3/2^n,{n, 1, Infinity})", //
        "26");
    check("Sum(n^k/c^n,{n, 1, Infinity})", //
        "PolyLog(-k,1/c)");
    check("Sum(n^k*c^(a*n),{n, 1, Infinity})", //
        "PolyLog(-k,c^a)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNSum001() {
    // NSum: Raw object -1 cannot be used as an iterator.
    check("NSum(0.0,{-1,-2,3})", //
        "NSum(0.0,{-1,-2,3})");
    check("NSum(0.0,{-1,-2,Sequence()})", //
        "NSum(0.0,{-1,-2,Sequence()})");

    // TODO multi dimensional case
    // check("approxSum = NSum((-1)^n*(2/n)^k/k^2, {n,2,Infinity}, {k,1,Infinity})", //
    // "");

    check("NSum(k, {k, 1, 10})", //
        "55.0");
    // PolyGamma(1, 100) = 0.01005016666333357139...
    check("approxSum = NSum(1/i^2, {i,100,Infinity})", //
        "0.0100502");
    // PolyGamma(1, 10^6) = 1.0000005000001666...*10^-6
    check("restSum = NSum(1/i^2, {i, 10^6,Infinity})", //
        "1.*10^-6");
    // PolyGamma(1, 100) - PolyGamma(1, 10^6) = 0.01004916666283357...
    check("approxSum - restSum", //
        "0.0100492");
    check("NSum(1/i^2, {i, 100, 10^6})", //
        "0.0100492");
    // E^(-5) = 0.006737946999085467...
    check("NSum((-5)^i/i!, {i, 0, Infinity})", //
        "0.00673795");
    //
    // -Zeta'(2+2*I) = -0.18217540270542394-I*0.13661831691171033
    check("NSum(Log(x)/x^(2+2*I), {x, 1,Infinity})", //
        "-0.182175+I*(-0.136618)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNSum002() {
    checkNumeric("NSum((-1)^(k-1)/k^(1.0+1.0/k), {k,1,Infinity})", //
        "0.7795115373932017");

    // the Euler-Maclaurin sum: 0.60552178888260044769...
    check("NSum(1/(n^2*Log(n)), {n,2,Infinity})", //
        "0.605522");

    // reciprocal power
    checkNumeric("NSum((-1)^(k-1)/k^1.5, {k,1,Infinity})", //
        "0.7651470246254165");
    checkNumeric("NSum((-1)^(k-1)/k, {k,1,Infinity})", //
        "0.6931471805598467");
    checkNumeric("NSum((-1)^(k-1)/(2*k-1), {k,1,Infinity})", //
        "0.7853981633974484");
    checkNumeric("NSum((-1)^(k-1)/k^0.5, {k,1,Infinity})", //
        "0.6048986434216348");
    checkNumeric("NSum((-1)^(k-1)/k^0.25, {k,1,Infinity})", //
        "0.5544873859140664");
    // checkNumeric("NSum((-1)^(k-1)/k^(1.0+1.0/k), {k,1,Infinity})", //
    // "0.7795115373932017");
    checkNumeric("NSum((-1)^(k-1)*Sin(1.0/k), {k,1,Infinity})", //
        "0.5507968481337556");

    // slow converging
    checkNumeric("NSum((-1)^(k-1)/Log(k+1), {k,1,Infinity})", //
        "0.9242998972228648");
    checkNumeric("NSum((-1)^(k-1)*Log(k+1)/(k+1), {k,1,Infinity})", //
        "0.1598689037423625");
    checkNumeric("NSum((-1)^(k-1)/Sqrt(Log(k+1)), {k,1,Infinity})", //
        "0.6902444509828015");
    checkNumeric("NSum((-1)^(k-1)/Log(Log(k+1)), {k,1,Infinity})", //
        "-11.477968013987114");
    checkNumeric("NSum((-1)^(k-1)*Log(k+1)/Sqrt(k+1), {k,1,Infinity})", //
        "0.19328883163929184");


    // alternating
    checkNumeric("NSum((-1)^(k)*Abs(Sin(k))/k, {k,1,Infinity})", //
        "-0.4050635483904829");
    checkNumeric("NSum((-1)^(k)/(k+Sin(k)), {k,1,Infinity})", //
        "-0.354546918699894");
    // new InfiniteSeries(k -> Math.pow(-1, k) * Math.abs(Math.sin(k)) / k, -0.4050635),
    // new InfiniteSeries(k -> Math.pow(-1, k) / (k + Math.sin(k)), -0.3545469),

    // really weird
    checkNumeric("NSum(1/(k^3 * Sin(k*Pi*Sqrt(2))), {k,1,Infinity})", //
        "-0.7917270296702067");
    checkNumeric("NSum(Sin(1+k)/Log(1+k), {k,1,Infinity})", //
        "0.6839137864182748");
    // new InfiniteSeries(k -> 1.0 / (Math.pow(k, 3) * Math.sin(k * Math.PI * Constants.SQRT2)),
    // -0.791727),
    // new InfiniteSeries(k -> Math.sin(1 + k) / Math.log(1 + k), 0.6839137) };
  }

  @Test
  public void testNSum003() {
    // check("NSum(E^x*Piecewise({{1/(E*x!), x >= 0}}, 0),{x,-Infinity,Infinity})", //
    // "");
    checkNumeric("NSum(1/E^(k^2), {k,-Infinity,Infinity})", //
        "1.7726372048266525");
  }

  /** The iterator variable is local: a global value of it does not reach the sum. */
  @Test
  @Tag(TestTags.SLOW)
  public void testNSumLocalIterator() {
    check("k = 5; {NSum(Exp(I*k/9.0), {k, 1, 12}) - Sum(Exp(I*j/9.0), {j, 1, 12}), k}", //
        "{0.0,5}");
    check("k = 5; {NSum(1/(k^2+k), {k, 1, Infinity}), k}", //
        "{1.0,5}");
    check("k = 5; NSum(1/(k*j), {k, 1, 4}, {j, 1, 3})", //
        "3.81944");
    // a bound with the variable is the local variable too, a later bound the iterator
    check("k = 4; NSum(1/3^k, {k, 1, k})", //
        "NSum(1/3^k,{k,1,k})");
    check("NSum(1/k^3, {k, 1, m})", //
        "NSum(1/k^3,{k,1,m})");
    check("k = 4; NSum(1/(j*3^k), {k, 1, 3}, {j, 1, k}) - Sum(1/(j*3^i), {i, 1, 3}, {j, 1, i})", //
        "0.0");
  }

  /**
   * The summand is evaluated once with the index symbolic, and that is what is summed: a test of
   * the index in a definition sees the symbol, not the numbers.
   */
  @Test
  public void testNSumSymbolicSummand() {
    check("gOdd(n_) := If(OddQ(n), 3, 1); NSum(gOdd(k), {k, 1, 10})", //
        "10.0");
    check("NSum(Boole(OddQ(k)), {k, 1, 20})", //
        "0.0");
    // a comparison with the symbolic index stays unevaluated
    check("NSum(If(k > 3, 1, 0), {k, 1, 6})", //
        "3.0");
    check("hEven(n_?EvenQ) := 5; hEven(n_) := 2; NSum(hEven(k), {k, 1, 4})", //
        "8.0");
    // a definition for integers doesn't match the symbol
    check("uInt(n_Integer) := n^2; NSum(uInt(k), {k, 1, 4})", //
        "30.0");
    // the global value of the index isn't used
    check("kk = 7; vOdd(n_) := If(OddQ(n), 3, 1); {NSum(vOdd(kk), {kk, 1, 10}), kk}", //
        "{10.0,7}");
    // the outer index is a number when the summand of the inner sum is evaluated
    check("fEven(n_) := If(EvenQ(n), 2, 5); NSum(fEven(i)*fEven(m), {i, 1, 4}, {m, 1, 3})", //
        "210.0");
    check("NSum(uNone(i), {i, 1, 2}, {m, 1, 3})", //
        "NSum(unone(i),{i,1,2},{m,1,3})");
    // all terms are zero
    check("NSum(If(OddQ(k), 1/k^3, 0), {k, 1, Infinity})", //
        "0.0");  }

  @Test
  public void testSumFactorial() {
    // 1!+1!+2!+6!
    // the Gamma of the iterator is summed like a factorial
    check("Sum(Gamma(1 + k), {k, 0, n})", //
        "-Subfactorial(-1)-(-1)^n*Gamma(2+n)*Subfactorial(-2-n)");
    check("Sum(k!, {k, 0, 7/2})", //
        "10");
    check("Sum(k!, {k, 0, 5})", //
        "154");
    check("Sum(k!, {k, 0, 10, 2})", //
        "3669867");
    check("Sum(k!, {k, 3, 6})", //
        "870");

    check("Length(IntegerDigits(Sum(k!, {k, 0, 400})))", //
        "869");
  }

  @Test
  public void testSumGeometricIndefinite() {
    // indefinite geometric sums via the Geometric algorithm (undetermined coefficients)
    check("Sum(a^i, i)", //
        "a^i/(-1+a)");
    check("Sum(q1^i*q2^i, i)", //
        "(q1*q2)^i/(-1+q1*q2)");
  }

  @Test
  public void testSumGosper() {
    // Gosper indefinite hypergeometric summation
    check("Sum(k*k!, k)", //
        "k!");
    // definite sum solved through the Gosper antidifference
    check("Sum(1/(i*(i+1)), {i, 1, n})", //
        "n/(1+n)");
  }

  @Test
  public void testSumMethodOption() {
    // Method->"..." forces one algorithm strictly
    check("Sum(a^i, i, Method->\"Geometric\")", //
        "a^i/(-1+a)");
    check("Sum(k*k!, k, Method->\"Gosper\")", //
        "k!");
    // a polynomial summand is rejected by the Gosper-only method
    check("Sum(a^i, i, Method->\"Gosper\")", //
        "a^i/(-1+a)");
    // the antidifference of a polynomial in the basis of the falling factorials
    check("Sum(k^2, k, Method->\"Polynomial\")", //
        "FactorialPower(k,2)/2+FactorialPower(k,3)/3");
    check("Sum(k^3, {k,1,n}, Method->\"Polynomial\")", //
        "FactorialPower(1+n,2)/2+FactorialPower(1+n,3)+FactorialPower(1+n,4)/4");
    check("Table(Sum(k^5, {k,3,n}, Method->\"Polynomial\")-Sum(k^5, {k,3,n}), {n,3,9})", //
        "{0,0,0,0,0,0,0}");
  }

  /** The polynomial part of an improper rational summand has the degree 2 or higher. */
  @Test
  public void testSumRationalWithPolynomialPart() {
    check("Sum((k^3+1)/(k+1/2), {k,1,n})", //
        "n/6+n^2/4+n^3/3+7/8*(-PolyGamma(0,3/2)+PolyGamma(0,3/2+n))");
    // the closed form agrees with the sum of the terms
    check("s=Sum(k^4/(k+a), {k,1,n});FreeQ(s,Sum)", //
        "True");
    check("Table(Simplify((s/.{a->2,n->m})-Total(Table(k^4/(k+2), {k,1,m}))), {m,1,6})", //
        "{0,0,0,0,0,0}");
    check("s=Sum(k^5/(k+a)^2, {k,2,n});FreeQ(s,Sum)", //
        "True");
    check("Table(Simplify((s/.{a->1,n->m})-Total(Table(k^5/(k+1)^2, {k,2,m}))), {m,2,6})", //
        "{0,0,0,0,0}");
  }

  @Test
  public void testSumEulerHarmonicNumber() {
    // Sum(HarmonicNumber(k)/k^2, {k, 1, Infinity})
    check("Sum(HarmonicNumber(k)/k^2, {k, 1, Infinity})", //
        "2*Zeta(3)");

    // Sum(HarmonicNumber(k, 2)/k^3, {k, 1, Infinity})
    check("Sum(HarmonicNumber(k, 2)/k^3, {k, 1, Infinity})", //
        "1/2*Pi^2*Zeta(3)-9/2*Zeta(5)");

    // Sum(HarmonicNumber(k)^2/k^2, {k, 1, Infinity})
    check("Sum(HarmonicNumber(k)^2/k^2, {k, 1, Infinity})", //
        "17/360*Pi^4");
  }

  @Test
  public void testSumHyperHarmonicNumber() {
    // partial sums of (generalized) harmonic numbers give hyperharmonic numbers
    check("Sum(HarmonicNumber(k), {k, 1, n})", //
        "HyperHarmonicNumber(2,n)");
    check("Sum(HarmonicNumber(k, 2), {k, 1, n})", //
        "HyperHarmonicNumber(2,n,2)");
    check("Sum(HarmonicNumber(k, r), {k, 1, n})", //
        "HyperHarmonicNumber(2,n,r)");
    check("Sum(HarmonicNumber(k), {k, 1, m})", //
        "HyperHarmonicNumber(2,m)");
    check("Sum(HarmonicNumber(k), {k, 1, 5})", //
        "87/10");
    check("Sum(HarmonicNumber(k, 2), {k, 1, 5})", //
        "3899/600");
    // the exponent must be free of the iteration variable
    check("Sum(HarmonicNumber(k, k), {k, 1, n})", //
        "Sum(HarmonicNumber(k,k),{k,1,n})");
  }

  @Test
  public void testSumTrigonometric() {
    // Sum(Sin(k)/k, {k, 1, Infinity})
    check("Sum(Sin(k)/k, {k, 1, Infinity})", //
        "1/2*(-1+Pi)");

    // Sum(Cos(k)/k, {k, 1, Infinity})
    check("Sum(Cos(k)/k, {k, 1, Infinity})", //
        "-Log(2*Sin(1/2))");

    // Sum(Sin(k)/k^2, {k, 1, Infinity})
    check("Sum(Sin(k)/k^2, {k, 1, Infinity})", //
        "Im(PolyLog(2,E^I))");
  }


  @Test
  public void testSumHypergeometric() {
    // Sum(z^k/(2*k)!, {k, 0, Infinity})
    check("Sum(z^k/(2*k)!, {k, 0, Infinity})", //
        "Cosh(Sqrt(z))");

    // Sum(2^k/Binomial(2*k, k), {k, 1, Infinity})
    check("Sum(2^k/Binomial(2*k, k), {k, 1, Infinity})", //
        "1+Pi/2");

    // Sum(1/Binomial(2*k, k), {k, 0, Infinity})
    check("Sum(1/Binomial(2*k, k), {k, 0, Infinity})", //
        "1/27*(36+2*Sqrt(3)*Pi)");

    // Sum(x^k, {k, 0, Infinity})
    check("Sum(x^k, {k, 0, Infinity})", //
        "1/(1-x)");
  }

  /**
   * A <code>{{e1,e2,...}}</code> iterator specification runs over the elements of the list without
   * assigning them to a variable; only the number of elements matters.
   */
  @Test
  public void testSumVariableLessListIterator() {
    check("Sum(k^s*HarmonicNumber(k), {{k, 1, n}})", //
        "3*k^s*HarmonicNumber(k)");
    check("Sum(x, {{1,2,3}})", //
        "3*x");
    check("Sum(x, {{a,b}})", //
        "2*x");
    check("Sum(f(x), {{}})", //
        "0");
    check("Sum(x, {{1,2,3}}, {{4,5}})", //
        "6*x");
  }

  @Test
  public void testSumGeometricSymbolicUpperLimit() {
    // the right hand side of the geometric rule used to carry a free `k` instead of the upper
    // limit, so every bound gave the same wrong answer
    check("Sum(2^i, {i,1,n})", //
        "2*(-1+2^n)");
    check("Sum(2^i, {i,1,m})", //
        "2*(-1+2^m)");
    check("Sum(a*b^i, {i,1,k})", //
        "(a*b*(-1+b^k))/(-1+b)");
  }

  @Test
  public void testSumHarmonicNumberLowerLimit() {
    // the HurwitzZeta form of this sum is a pole for the exponent -1
    check("Sum(1/i, {i,2,n})", //
        "-1+HarmonicNumber(n)");
    check("Sum(1/i, {i,a,b})", //
        "-HarmonicNumber(-1+a)+HarmonicNumber(b)");
    check("Sum(1/k^2, {k,2,n})", //
        "-1+HarmonicNumber(n,2)");
    check("Sum(1/i, {i,3,10})", //
        "3601/2520");
    // a symbolic exponent with a symbolic lower limit keeps the HurwitzZeta form
    check("Sum(k^a, {k,j,n})", //
        "HurwitzZeta(-a,j)-HurwitzZeta(-a,1+n)");
  }

  @Test
  public void testSumBinomialTheorem() {
    check("Sum(Binomial(n,i)*x^i, {i,0,n})", //
        "(1+x)^n");
    check("Sum(Binomial(n,i)*x^i*y^(n-i), {i,0,n})", //
        "(x+y)^n");
    check("Sum(Binomial(n,i), {i,0,n})", //
        "2^n");
    // the closed form has to agree with the unrolled sum
    check("Sum(Binomial(3,i)*2^i, {i,0,3})", //
        "27");
    check("((1+x)^n /. {n->3, x->2})", //
        "27");
  }

  @Test
  public void testSumRational() {
    check("Sum(1/(i+a), {i,1,n})", //
        "-PolyGamma(0,1+a)+PolyGamma(0,1+a+n)");
    check("Sum(1/(i+3), {i,1,n})", //
        "-11/6+HarmonicNumber(3+n)");
    check("Sum(1/(2*i+1)^2, {i,1,n})", //
        "1/4*(-4+Pi^2/2-PolyGamma(1,3/2+n))");
    check("Sum((i^2+1)/(i+1), {i,1,n})", //
        "-n/2+n^2/2+2*(-1+HarmonicNumber(1+n))");
    // a telescoping sum keeps its elementary closed form, Gosper runs before the partial fractions
    check("Sum(1/(i*(i+1)), {i,1,n})", //
        "n/(1+n)");
  }

  @Test
  public void testSumRationalInfinity() {
    check("Sum(1/(i^2+i*x), {i,1,Infinity})", //
        "(EulerGamma+PolyGamma(0,1+x))/x");
    check("Sum(1/(i+a)^2, {i,1,Infinity})", //
        "PolyGamma(1,1+a)");
    check("Sum(1/(i*(i+2)), {i,1,Infinity})", //
        "3/4");
    check("Sum(1/(i*(i+1)*(i+2)), {i,1,Infinity})", //
        "1/4");
    // divergent: the first order coefficients do not cancel
    check("Sum(1/(i+1), {i,1,Infinity})", //
        "Sum(1/(1+i),{i,1,Infinity})");
  }

  @Test
  public void testSumStep() {
    check("Sum(k, {k,1,n,2})", //
        "(1+Floor(1/2*(-1+n)))^2");
    check("Sum(k, {k,0,n,2})", //
        "-1-Floor(n/2)+(1+Floor(n/2))^2");
    check("Sum(2^k, {k,1,n,2})", //
        "-2/3+2^(1+2*(1+Floor(1/2*(-1+n))))/3");
    // the closed form has to agree with the unrolled sum
    check("Sum(k, {k,1,9,2})", //
        "25");
    check("((1+Floor(1/2*(-1+n)))^2 /. n->9)", //
        "25");
    check("Sum(x, {x,10,3,-4})", //
        "16");
  }

  /** A step of 0 would iterate forever. */
  @Test
  public void testSumZeroStep() {
    check("Sum(i, {i,1,5,0})", //
        "Sum(i,{i,1,5,0})");
  }

  @Test
  public void testSumListSummand() {
    check("Sum({i,i^2}, {i,1,n})", //
        "{1/2*n*(1+n),1/6*n*(1+n)*(1+2*n)}");
    check("Sum({i,1}, {i,1,3})", //
        "{6,3}");
  }

  @Test
  public void testDifferenceRoot() {
    // the inner sum over i has the closed form c*(PolyGamma(0,n+2-j)-PolyGamma(0,2-j)); the
    // outer sum over j has none, so the sum stays unevaluated as a whole
    check("Sum(c/(i-j+1), {j,i+1,n}, {i,1,n})", //
        "Sum(c/(1+i-j),{j,1+i,n},{i,1,n})");
    check("Sum((-1)^(j-1)*Gamma(j),{j,1,n-1})", //
        "DifferenceRoot[Function({y,n},{-n*y(n)-y(1+n)+n*y(1+n)+y(2+n)==0,y(1)==0,y(2)==1})][n]");
  }

  @Test
  public void testSpeculativeSolveIsQuiet() {
    // the methods tried before the PolyGamma form solve systems with no solution: their messages
    // must not reach the caller
    check("Check(Sum(1/(j+b), {j, 1, m}), failed)", //
        "-PolyGamma(0,1+b)+PolyGamma(0,1+b+m)");
    check("Check(Sum(1/(2*j+b), {j, 0, m}), failed)", //
        "1/2*(-PolyGamma(0,b/2)+PolyGamma(0,1+b/2+m))");
  }

  @Test
  public void testTrigFactorsInGosper() {
    // a shift by the half period gives a rational term ratio
    check("Sum(Cos(Pi*j)/3^j,{j,0,m})", //
        "3/4-Cos((1+m)*Pi)/(4*3^m)");
    // any other angle has a closed form of its own
    check("Sum(Sin(2*(k-j)*y),{j,0,k-1})", //
        "Csc(y)*Sin(k*y)*Sin((1+k)*y)");
  }

  @Test
  public void testFiniteRangeIsWrittenOut() {
    // a symbolic summand over a short integer range is written out, not put in closed form
    check("Sum(Binomial(5, k)*z^k, {k, 0, 5})", //
        "1+5*z+10*z^2+10*z^3+5*z^4+z^5");
    check("Sum(z^i, {i, 1, 4})", //
        "z+z^2+z^3+z^4");
    check("Sum(z^i*w^j, {i, 0, 1}, {j, 0, 1})", //
        "1+w+z+w*z");
    check("Expand((z+3)^40) === Sum(Binomial(40, k)*z^k*3^(40 - k), {k, 0, 40})", //
        "True");
    // terms which are not rational numbers are written out too
    check("Sum(E^i, {i, 0, 3})", //
        "1+E+E^2+E^3");
    check("Sum(Sqrt(3)^i, {i, 0, 3})", //
        "4+4*Sqrt(3)");
    // a rational summand keeps the closed form, a symbolic range too
    check("Sum(k, {k, 1, 10^12})", //
        "500000000000500000000000");
    check("Sum(z^i, {i, 0, n})", //
        "(-1+z^(1+n))/(-1+z)");
  }

  @Test
  public void testRecursiveDefinitionOverSeveralIterators() {
    // the inner sum is evaluated with the outer variable set, not with a symbolic one, which would
    // match the general rule and recurse without end
    check("h(_, 1) = 1; h(1, _) = 1; " //
        + "h(m_, n_) := h(m, n) = Sum(h(i, j), {i, 1, m - 1}, {j, 1, n - 1}) + m; h(4, 4)", //
        "30");
    check("v(1) = 2; v(n_) := v(n) = Sum(v(i)*v(j), {i, 1, n - 1}, {j, 1, i}); Array(v, 5)", //
        "{2,4,28,980,994700}");
    check("u(m_, n_) := m + n - Sum(u(i, j)*Binomial(m, i), {i, 1, m - 1}, {j, 1, n - 1}); " //
        + "Table(u(m, n), {m, 1, 3}, {n, 1, 3})", //
        "{{2,3,4},{3,0,-5},{4,-10,-18}}");
    // without a user definition the inner sum still gets its closed form
    check("Sum(i^2*j, {i, 1, 10^6}, {j, 1, 10^6})", //
        "166667083333666666750000000000");
    // a long range over a user definition keeps its closed form too, it isn't summed term by term
    check("sq(x_) := x^2; Sum(sq(i)*j, {i, 1, 10^6}, {j, 1, 10^6})", //
        "166667083333666666750000000000");
  }

  @Test
  public void testSummandWithStructuralFunctionOverSeveralIterators() {
    // Numerator(m/2) is m for a symbolic m, but 1 at m=1
    check("Sum(Numerator(m/2), {m, 1, 4}, {k, 1, 2})", //
        "14");
    check("Sum(Denominator(m/2)*k, {m, 1, 4}, {k, 1, 2})", //
        "18");
  }

  @Test
  public void testSummandWithPredicateOverSeveralIterators() {
    // a predicate of an outer iterator variable is decided for each of its values, not once for a
    // symbolic one, for which EvenQ(m) is False
    check("Sum(If(EvenQ(m), 3, 1), {m, 1, 5}, {k, 1, 2})", //
        "18");
    check("Sum(If(OddQ(m + k), z, 1), {m, 1, 2}, {k, 1, 3})", //
        "3+3*z");
    check("w = {3, 4, 4}; Sum(If(EvenQ(w[[m]]), 2, 5), {m, 1, Length(w)}, {k, 1, 2})", //
        "18");
    check("Sum(Switch(m, 2, 10, _, 1), {m, 1, 3}, {k, 1, 4})", //
        "48");
  }

  @Test
  public void testBinomialTheoremWithIntegerUpperBound() {
    // the closed form (1+x)^n is 0^0 for x == -1 and n == 0, the sum itself is 1
    check("Sum((-1)^k*Binomial(0, k)*(3^(5-k)-2)^2, {k, 0, 0})", //
        "58081");
    check("Sum((-1)^k*Binomial(0, k), {k, 0, 0})", //
        "1");
    check("Table(Sum((-1)^k*Binomial(m, k), {k, 0, m}), {m, 0, 3})", //
        "{1,0,0,0}");
    check("Sum(Binomial(0, k)*a^k*(-a)^(0-k), {k, 0, 0})", //
        "1");
    check("Sum(Binomial(3, k)*z^k, {k, 0, 3})", //
        "1+3*z+3*z^2+z^3");
    // a symbolic upper bound: 1 for m == 0, 0 for every other m
    check("Sum((-1)^j*Binomial(m, j)*5, {j, 0, m})", //
        "5*KroneckerDelta(m)");
    check("Sum((-1)^j*Binomial(m, j), {j, 0, m}) /. m -> 0", //
        "1");
  }

  @Test
  public void testFibonacciGeneratingFunction() {
    check("Sum(Fibonacci(k)^3*z^k, {k, 0, Infinity})", //
        "(z-2*z^2-z^3)/(1-3*z-6*z^2+3*z^3+z^4)");
    check("Sum(LucasL(k)^2*z^k, {k, 2, Infinity})", //
        "(z^2*(9-2*z-z^2))/(1-2*z-2*z^2+z^3)");
    check("Sum(k^2*Fibonacci(3*k-1)*z^k, {k, 1, Infinity})", //
        "(z*(-1-8*z+6*z^2-16*z^3+3*z^4))/(-1+12*z-45*z^2+40*z^3+45*z^4+12*z^5+z^6)");
    check("Sum(Fibonacci(k)*LucasL(2*k)*z^(3*k+1), {k, 0, Infinity})", //
        "(z*(3*z^3-2*z^6-3*z^9))/(1-3*z^3-6*z^6+3*z^9+z^12)");
    check("Sum(b*Fibonacci(k)^2*(2*z)^k, {k, 0, Infinity})", //
        "(2*b*(z-2*z^2))/(1-4*z-8*z^2+8*z^3)");
    check("Sum(Fibonacci(-k)*z^k, {k, 0, Infinity})", //
        "-z/(-1-z+z^2)");
    check("Sum(Fibonacci(k)*Sqrt(3)^k*z^k, {k, 0, Infinity})", //
        "(Sqrt(3)*z)/(1-Sqrt(3)*z-3*z^2)");
    check("Sum(Fibonacci(k)*(1/3)^(k/2), {k, 0, Infinity})", //
        "Sqrt(3)/(2-Sqrt(3))");
    // inside the radius of convergence 1/GoldenRatio
    check("Sum(Fibonacci(k)/3^k, {k, 0, Infinity})", //
        "3/5");
    check("Sum(Fibonacci(k)^2/7^k, {k, 1, Infinity})", //
        "21/116");
    check("Sum(Fibonacci(k)*(-1/2)^k, {k, 0, Infinity})", //
        "-2/5");
    check("Sum(Fibonacci(k)*(4/7)^k, {k, 0, Infinity})", //
        "28/5");
    check("Sum(Fibonacci(k)*(I/2)^k, {k, 0, Infinity})", //
        "-4/29+I*10/29");
    // 0^0 == 1 in the first term
    check("Sum(LucasL(k)*0^k, {k, 0, Infinity})", //
        "2");
    check("Sum(LucasL(k)*0^k, {k, 1, Infinity})", //
        "0");
    check("Sum(Fibonacci(k)*2^(k+1)*z^k, {k, 0, Infinity})", //
        "(-4*z)/(-1+2*z+4*z^2)");
    check("Sum(Fibonacci(k)*(5/8)^k, {k, 0, Infinity})", //
        "Sum((5/8)^k*Fibonacci(k),{k,0,Infinity})");
    // the denominators of (1-x)*Sum(Fibonacci(k)^n*x^k, ...)
    check("Table(CoefficientList(Denominator(Together((1-x)*Sum(Fibonacci(k)^n*x^k, {k, 0, Infinity}))), x), {n, 1, 4})", //
        "{{-1,1,1},{1,-2,-2,1},{1,-3,-6,3,1},{1,-4,-19,-4,1}}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testGosperFreeParameter() {
    // the key equation has a solution for m == 0 only; it isn't an antidifference for symbolic m.
    // Binomial(n-2*k,m) vanishes for m > n, so large sample values of m don't reveal that
    check("Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k,k)", //
        "Sum((-1/4)^k*Binomial(-2*k+n,m)*Binomial(-k+n,k),k)");
    check("Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k,{k,0,n},Method->\"Gosper\")", //
        "Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k,{k,0,n},Method->Gosper)");
    // Zeilberger's algorithm sums it for an integer m
    check("Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k,{k,0,n})", //
        "ConditionalExpression(2^(m-n)*Binomial(1+m+n,-m+n),m>=0)");
    // Gosper sums with a free parameter
    check("Sum((-1)^k*Binomial(n,k),{k,0,m})", //
        "(-(-1)^(1+m)*(1+m)*Binomial(n,1+m))/n");
    check("Sum(Pochhammer(a,k)/k!,{k,0,n})", //
        "((1+n)*Pochhammer(a,1+n))/(a*(1+n)!)");
  }

  /** A binomial with an index-dependent argument is summed term by term for numeric bounds. */
  @Test
  public void testSumBinomialTermByTerm() {
    // Binomial(-1,0) is 1, although Binomial(k-1,k) is 0 for a symbolic k
    check("Sum(Binomial(k-1,k), {k,0,0})", //
        "1");
    check("Sum(Binomial(j-3,j)*2^j, {j,0,4})", //
        "1");
    check("Table(Sum(Binomial(2*n+k-1,k)*Binomial(2*n+k,n-k), {k,0,n}), {n,0,4})", //
        "{1,4,36,370,4012}");
    check("Sum(Multinomial(k-1,1-k), {k,0,2})", //
        "1");
  }

  @Test
  public void testOuterValueOfIndex() {
    // the summand runs over the index without its outer value: no message of a step which
    // takes the value for the index
    check("Check(Block({j = 2}, Sum(1/(j*(j + 2)), {j, 1, Infinity})), $Failed)", //
        "3/4");
    check("Check(Block({j = 5}, Sum(j/3^j, {j, 0, Infinity})), $Failed)", //
        "3/4");
    // the bounds see the outer value
    check("Block({j = 4}, Sum(1/2^j, {j, 1, j}))", //
        "15/16");
  }

  @Test
  public void testSumPiecewiseOverTheRange() {
    // a symbolic range: no Gosper ratio of the Piecewise term
    check("Sum(Piecewise({{k,k>=0}},0),{k,m,n})", //
        "Sum(Piecewise({{k,k>=0}},0),{k,m,n})");
    // the condition holds for all k of the range
    check("Sum(PDF(PoissonDistribution(3/2),k),{k,0,Infinity})", //
        "1");
    check("Sum(PDF(GeometricDistribution(1/3),k),{k,0,Infinity})", //
        "1");
    check("Sum(Piecewise({{k,k<0},{k^2,k>=1}},5),{k,1,n})", //
        "1/6*n*(1+n)*(1+2*n)");
  }

  /** Sums of Catalan, Fibonacci, Lucas and Stirling numbers and of derangements. */
  @Test
  public void testSumOfSpecialNumbers() {
    check("Sum(CatalanNumber(k)*x^k,{k,0,Infinity})", //
        "2/(1+Sqrt(1-4*x))");
    check("Sum(CatalanNumber(k)/4^k,{k,0,Infinity})", //
        "2");
    check("Sum(CatalanNumber(k)/8^k,{k,0,Infinity})", //
        "4-2*Sqrt(2)");
    check("Sum(Binomial(2*k,k)/(4^k*(1+k)),{k,0,Infinity})", //
        "2");
    check("Sum(Binomial(k,r),{k,r,n})", //
        "Binomial(1+n,1+r)");
    check("Sum(k*Fibonacci(k),{k,1,n})", //
        "2+n*Fibonacci(2+n)-Fibonacci(3+n)");
    check("Table((Sum(k*LucasL(k+3),{k,-2,n})/.n->m)-Sum(k*LucasL(k+3),{k,-2,m}),{m,-2,4})", //
        "{0,0,0,0,0,0,0}");
    check("Table((Sum(LucasL(2*k+3),{k,-2,n})/.n->m)-Sum(LucasL(2*k+3),{k,-2,m}),{m,-2,4})", //
        "{0,0,0,0,0,0,0}");
    check("Sum(CatalanNumber(k)*CatalanNumber(n-k),{k,0,n})", //
        "CatalanNumber(1+n)");
    check("Sum(Fibonacci(k),{k,0,n})", //
        "-1+Fibonacci(2+n)");
    check("Sum(Fibonacci(k)^2,{k,0,n})", //
        "Fibonacci(n)*Fibonacci(1+n)");
    check("Sum(Fibonacci(2*k),{k,1,n})", //
        "-1+Fibonacci(1+2*n)");
    check("Table((Sum(LucasL(3*k+2),{k,2,n})/.n->m)-Sum(LucasL(3*k+2),{k,2,m}),{m,2,5})", //
        "{0,0,0,0}");
    check("Sum(StirlingS2(n,k),{k,0,n})", //
        "BellB(n)");
    check("Sum(StirlingS2(n,k)*x^k,{k,0,n})", //
        "BellB(n,x)");
    check("Sum(StirlingS1(n,k)*x^k,{k,0,n})", //
        "FactorialPower(x,n)");
    check("Sum(Subfactorial(k)*Binomial(n,k),{k,0,n})", //
        "n!");
  }

  @Test
  public void testNonIntegerUpperBound() {
    // the iterator stops at the last value below the bound
    check("Sum(x^j*(j+2), {j, 0, 5/2})", //
        "2+3*x+4*x^2");
    check("Sum(x^j, {j, 0, -1/3})", //
        "0");
    check("Sum(x^j, {j, 1, 9/2, 2})", //
        "x+x^3");
    check("Sum(x^j*y^k, {j, 0, 1/2}, {k, 0, 3/2})", //
        "1+y");
    check("Table(Sum(x^j*(j+1), {j, 0, n/3}), {n, 0, 3})", //
        "{1,1,1,1+2*x}");
    check("Sum(x^j, {j, 0, Pi})", //
        "1+x+x^2+x^3");
    check("Sum(x^j, {j, 0, -Pi})", //
        "0");
    // an inexact upper bound with an exact start and step: the values of j stay exact
    check("Sum(x^j*(j+2), {j, 0, 3.5})", //
        "2+3*x+4*x^2+5*x^3");
    check("Sum(x^j, {j, 0, 2.})", //
        "1+x+x^2");
    check("Sum(x^j, {j, 1, 6.5, 2})", //
        "x+x^3+x^5");
    check("Sum(x^j, {j, 0, -0.25})", //
        "0");
  }

  @Test
  public void testNumericIteratorSummandWithInnerSum() {
    // the summand is evaluated for each value of j; the definition of w has a sum over j of its own
    check("w(m_) := If(m <= 0, 1, Sum(w(m - j)*y^j, {j, 1, m})); " //
        + "Sum(w(3 - j)*(j + 1), {j, 0, 1})", //
        "4*y^2+4*y^3");
    check("v(m_, r_) := If(m == 0, 1, If(r < 1, 0, " //
        + "Sum(y^j*v(m - r*j, Min(m - r*j, r - 1))*(j + 1), {j, 0, Floor(m/r)}))); " //
        + "Table(Expand(v(m, m)), {m, 0, 3})", //
        "{1,2*y,2*y+3*y^2,2*y+4*y^2+4*y^3}");
    // a summand written as a sum is still split: each term has a closed form
    check("Sum(Binomial(10^5, k) + k, {k, 0, 10^5}) == 2^100000 + 5000050000", //
        "True");
  }
}
