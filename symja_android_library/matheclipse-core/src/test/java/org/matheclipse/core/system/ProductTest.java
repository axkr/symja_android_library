package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;

public class ProductTest extends ExprEvaluatorTestCase {

  @Test
  public void testProduct001() {
    // Config.MAX_BIT_LENGTH = Integer.MAX_VALUE;
    // check("AbsoluteTiming(Product(i,{i,1,10^6});)", //
    // "");
    // prints RecursionLimitExeceeded
    check("Product(f(x), {x, x, x+1})", //
        "Product(f(x),{x,x,1+x})");

    // message Product: Argument {} at position 2 does not have the correct form for an iterator.
    check("Product(-3/2,\"\",{-1/2,-2,3},-1+I,{0,0,0,0})", //
        "Product(-3/2,,{-1/2,-2,3},-1+I,{0,0,0,0})");

    check("Product(i^2,x)", //
        "(i^2)^(-1+x)");
    check("Product(i^2,Indeterminate)", //
        "Product(i^2,Indeterminate)");
    check("Product(f(x), {k,n, n-1})", //
        "1");
    check("Product(f(x), {k,3, 1/2})", //
        "1");
    check("Product(f(x), {x, x, x})", //
        "f(x)");
    check("Product(f(x), {x, a, a+1})", //
        "f(a)*f(1+a)");
  }

  @Test
  public void testProductQPochhammer() {
    // a factor 1 + m(k) with a geometric m: QPochhammer(-m(from), m(k+1)/m(k))
    check("Product(1-u/5^r,{r,1,Infinity})", //
        "QPochhammer(u/5,1/5)");
    check("Product(1/(1-z*s^k),{k,0,Infinity})", //
        "1/QPochhammer(z,s)");
    check("Product((1+u*t^(3*r))^2,{r,1,Infinity})", //
        "QPochhammer(-t^3*u,t^3)^2");
    check("Product(1+(-1)^k*u/2^k,{k,2,Infinity})", //
        "QPochhammer(-u/4,-1/2)");
    // the ratio of (t^2)^(k/2) is Sqrt(t^2), not t
    check("Product(1-u*(t^2)^(k/2),{k,0,Infinity})", //
        "QPochhammer(u,Sqrt(t^2))");
    // the ratio 3 is outside the unit circle
    check("Product(1-u*3^k,{k,0,Infinity})", //
        "Product(1-3^k*u,{k,0,Infinity})");
  }

  @Test
  public void testProduct002() {
    check("Product(k^p, {k,1,k-1})", //
        "((-1+k)!)^p");
    check("Product(k^p, k)", //
        "((-1+k)!)^p");
    check("Product(k^3, {k, 1, n})", //
        "(n!)^3");
  }

  @Test
  public void testProduct003() {
    check("Product(0, {k, a, Infinity})", //
        "0");
    check("Product(1, {k, a, Infinity})", //
        "1");
    check("Product(42, {k, a, Infinity})", //
        "Infinity");
    // {k,a,n} assumes a<=k<=n
    check("Product(2, {k, a, n})", //
        "2^(1-a+n)");
  }

  @Test
  public void testProduct004() {
    // {k,1,n} assumes 1<=k<=n
    check("Product(k^3, {k, 1, n})", //
        "(n!)^3");

    check("Product(i^2, {i,11,2})", //
        "1");
    check("Product(i^2, {i,11,2,-1})", //
        "1593350922240000");
    check("Product(i^2, {i,2,11})", //
        "1593350922240000");
    check("Product(i^2, {i,m,n})", //
        "Pochhammer(m,1-m+n)^2");
    check("Product(i^2, {i,k,k+j})", //
        "Pochhammer(k,1+j)^2");

    check("Product(a, {a, 1, 5})", //
        "120");
    check("Product(f(a), {a, 1, 5})", //
        "f(1)*f(2)*f(3)*f(4)*f(5)");
    check("Product(a^2, {a, 4})", //
        "576");
    check("Product(a + b, {a, 1, 2}, {b, 1, 3})", //
        "1440");
  }

  @Test
  public void testProduct005() {

    check("Product(k, {k, 1, 10})", //
        "3628800");
    check("10!", //
        "3628800");
    check("Product(x^k, {k, 2, 20, 2})", //
        "x^110");
    check("Product(2 ^ i, {i, 1, n})", //
        "2^(1/2*n*(1+n))");
    check("Product(k, {k, 3, n})", //
        "n!/2");
    check("Product(k, {k, 10, n})", //
        "n!/362880");

    check("primorial(0) = 1", //
        "1");
    check("primorial(n_Integer) := Product(Prime(k), {k, 1, n})", //
        "");
    check("primorial(12)", //
        "7420738134810");
  }

  @Test
  public void testProduct006() {

    check("Product(i^2 - i + 10 ,{i,1,10})", //
        "1426481971200000");
    check("Product(a^i, {i, n})", //
        "a^(1/2*n*(1+n))");
    check("Product(c, {j, 2}, {i, 1, j})", //
        "c^3");
    check("Product(c, {i, 1, j}, {j, 2})", //
        "(c^2)^j");
    check("Product(c, {i, 1, j}, {j, 1, 2})", //
        "(c^2)^j");
    check("Product(c, {i, 1, n})", //
        "c^n");
    check("Product(c+n, {i, 1, n})", //
        "(c+n)^n");
    check("Product(c+n, {i, 0, n})", //
        "(c+n)^(1+n)");
    check("n!", //
        "n!");
    check("$prod(x_,{x_,1,m_}) := m!; $prod(i0, {i0, 1, n0})", //
        "n0!");
    check("Product(i0, {i0, 1, n0})", //
        "n0!");
    check("Product(i^2, {i, 1, n})", //
        "(n!)^2");
    check("Product(i0^2, {i0, 0, n0})", //
        "0");
    check("Product(4*i0^2, {i0, 0, n0})", //
        "0");
    check("Product(i0^3, {i0, 1, n0})", //
        "(n0!)^3");
    check("Product(i0^3+p^2, {i0, 1, n0})", //
        "Product(i0^3+p^2,{i0,1,n0})");
    check("Product(p, {i0, 1, n0})", //
        "p^n0");
    check("Product(p+q, {i0, 1, n0})", //
        "(p+q)^n0");
    check("Product(p, {i0, 0, n0})", //
        "p^(1+n0)");
    check("Product(4, {i0, 0, n0})", //
        "4^(1+n0)");
  }

  @Test
  public void testProduct007() {
    check("Product(c, {i, 1, n}, {j, 1, n})", //
        "(c^n)^n");
    check("Product(c, {j, 1, n}, {i, 1, j})", //
        "c^(1/2*n*(1+n))");
    check("Product(f(i, j), {i, 1, 3}, {j, 1, 3})", //
        "f(1,1)*f(1,2)*f(1,3)*f(2,1)*f(2,2)*f(2,3)*f(3,1)*f(3,2)*f(3,3)");
    check("Product(f(i, j), {i, 1, 3, 2}, {j, 1, 3, 1/2})", //
        "f(1,1)*f(1,3/2)*f(1,2)*f(1,5/2)*f(1,3)*f(3,1)*f(3,3/2)*f(3,2)*f(3,5/2)*f(3,3)");
    // check("Product(2^(j + i0), {i0, 1, p}, {j, 1, i0})", "");
  }

  @Test
  public void testProduct008() {
    check("Product(x,{x,10})", //
        "3628800");
    check("Product(x,{x,0,1})", //
        "0");
    check("Product(x,{x,0,10,2})", //
        "0");
    check("Product(x,{x,1,1})", //
        "1");
    check("Product(x,{x,1,5})", //
        "120");
    check("Product(x,{x,3,2,-1})", //
        "6");
    check("Product(x,{x,10,3,-4})", //
        "60");
    // use default value "1" for iterator with invalid range
    check("Product(x,{x,1,0})", //
        "1");
    check("Product(x,{x,2,3,-1})", //
        "1");
  }

  @Test
  public void testProduct009() {
    check("Product(x,{x,0,-1,2})", //
        "1");
  }

  @Test
  public void testProduct010() {
    check("Product(x,{a,10,z})", //
        "x^(-9+z)");
    check("Product(x,{a,b,c})", //
        "x^(1-b+c)");
  }

  @Test
  public void testProduct011() {
    check("Product(i^(x),{i,1,n})", //
        "(n!)^x");
  }
  //
  // @Test
  // public void testNProduct001() {
  // check("NProduct(1+E^(2/3*I*n)/n^2, {n, 1, Infinity})", //
  // "1.43706+I*1.07945");
  // check("NProduct(1+1/i^2, {i, 1, Infinity})", //
  // "3.67607");
  // }
  //
  // @Test
  // public void testNProduct002() {
  // check("NProduct(1+1/2^i, {i,0,Infinity,2})", //
  // "2.71182");
  // check("NProduct(1+1/2^(2*j), {j,0,Infinity})", //
  // "2.71182");
  // }

  @Test
  public void testProduct013() {
    // the Gamma quotient of the infinite product, Gamma(1/2)^2/(Gamma(1/2-x)*Gamma(1/2+x))
    check("Product(1-4*x^2/(2*n-1)^2,{n,1,Infinity})", //
        "Cos(Pi*x)");
    check("Product(1-4*x^2/(1-4*n+4*n^2),{n,1,Infinity})", //
        "Cos(Pi*x)");
    check("Product(1-x^2/n^2,{n,1,Infinity})", //
        "Sin(Pi*x)/(Pi*x)");

  }

  @Test
  public void testProduct014() {
    check("Product(f(2^k*x), {k, 0, 2})", //
        "f(x)*f(2*x)*f(4*x)");
    check("{Cos(2^0*x),Cos(2^1*x),Cos(2^2*x)}", //
        "{Cos(x),Cos(2*x),Cos(4*x)}");
    check("Product(Cos(2^k*x), {k, 0, 2})", //
        "Cos(x)*Cos(2*x)*Cos(4*x)");
  }

  @Test
  public void testSymbolicProduct015() {
    // Linear scaling with fractional bounds
    // Product(k + 1/2, {k, 1, n}) -> Pochhammer(3/2, n)
    check("Product(k + 1/2, {k, 1, n})", //
        "(2*Gamma(3/2+n))/Sqrt(Pi)");

    // Linear scaling with A != 1
    // Product(3*k + 2, {k, 1, n}) -> 3^n * Pochhammer(5/3, n)
    check("Product(3*k + 2, {k, 1, n})", //
        "(3^n*Gamma(5/3+n))/Gamma(5/3)");

    // Negative coefficients
    // Product(1 - 2*k, {k, 1, n}) -> (-2)^n * Pochhammer(1/2, n)
    check("Product(1 - 2*k, {k, 1, n})", //
        "((-2)^n*Gamma(1/2+n))/Sqrt(Pi)");
  }

  @Test
  public void testSymbolicProduct016() {
    // a shifted factor gives Gamma, Product(k, {k,3,n}) gives n!/2
    check("Product(k + 2, {k, 1, n})", //
        "Gamma(3+n)/2");

    // Product(k + 3, {k, 1, n}) -> Pochhammer(1, n + 3) / Pochhammer(1, 3) -> / 6
    check("Product(k + 3, {k, 1, n})", //
        "Gamma(4+n)/6");
  }

  @Test
  public void testSymbolicProduct017() {
    // Intercepting Exponential Products (Product(base^expr) -> base^Sum(expr))

    // Product(E^(2^k), {k, 1, m-1}) -> E^(-2 + 2^m)
    check("Product(E^(2^k), {k, 1, m-1})", //
        "E^(-2+2^m)");

    // Product(E^(3*k), {k, 1, n}) -> E^(3/2*n*(1+n))
    check("Product(E^(3*k), {k, 1, n})", //
        "E^(3/2*n*(1+n))");

    // Product(2^(k^2), {k, 1, n}) -> 2^(1/6*n*(1+n)*(1+2*n))
    check("Product(2^(k^2), {k, 1, n})", //
        "2^(1/6*n*(1+n)*(1+2*n))");
  }

  @Test
  public void testSymbolicProduct018() {
    // Factored polynomials and powers
    // Product((2*k + 3)^2, {k, 1, n}) -> (2^n * Pochhammer(5/2, n))^2 -> 4^n * Pochhammer(5/2, n)^2
    check("Product((2*k + 3)^2, {k, 1, n})", //
        "(4^(2+n)*Gamma(5/2+n)^2)/(9*Pi)");

    // Product((k + 1/2) * (k + 3/2), {k, 1, n})
    // Resolves independently and multiplies: Pochhammer(3/2, n) * Pochhammer(5/2, n)
    check("Product((k + 1/2) * (k + 3/2), {k, 1, n})", //
        "8/3*(Gamma(3/2+n)*Gamma(5/2+n))/Pi");
  }


  @Test
  public void testProductBasic() {
    // Product(k, {k, 1, 5})
    check("Product(k, {k, 1, 5})", //
        "120");

    // Product(x, {k, 1, n})
    check("Product(x, {k, 1, n})", //
        "x^n");

    // Product(k, {k, 1, n})
    check("Product(k, {k, 1, n})", //
        "n!");
  }

  @Test
  public void testProductTelescoping() {
    // Product((k+1)/k, {k, 1, n})
    check("Product((k+1)/k, {k, 1, n})", //
        "1+n");

    // Product(k/(k+1), {k, 1, n})
    check("Product(k/(k+1), {k, 1, n})", //
        "1/(1+n)");
  }

  @Test
  public void testProductExponential() {
    // Product(E^k, {k, 1, n})
    check("Product(E^k, {k, 1, n})", //
        "E^(1/2*n*(1+n))");

    // Product(E^(1/k^2), {k, 1, Infinity})
    check("Product(E^(1/k^2), {k, 1, Infinity})", //
        "E^(Pi^2/6)");
  }

  @Test
  public void testProductDouble() {
    // Product(Product(x, {j, 1, m}), {k, 1, n})
    check("Product(Product(x, {j, 1, m}), {k, 1, n})", //
        "(x^m)^n");

    // Product(j*k, {j, 1, 3}, {k, 1, 3})
    check("Product(j*k, {j, 1, 3}, {k, 1, 3})", //
        "46656");
  }

  /**
   * A list style iterator <code>{e, {2,1,1,1}}</code> has no lower/upper limit and no step, so the
   * symbolic reduction must be skipped for it and the numerical unrolling used instead.
   */
  @Test
  public void testProductList() {
    check("Product(e+1,{e,{2,1,1,1}})", //
        "24");
    check("Product(e,{e,{2,1,1,1}})", //
        "2");
    check("Product(e^2,{e,{1,2,3}})", //
        "36");
    // term free of the iterator variable
    check("Product(2,{e,{1,2,3}})", //
        "8");
    check("Product(e+1,{e,{}})", //
        "1");
  }

  /**
   * A <code>{{e1,e2,...}}</code> iterator specification runs over the elements of the list without
   * assigning them to a variable; only the number of elements matters.
   */
  @Test
  public void testProductVariableLessListIterator() {
    check("Product(x, {{1,2,3}})", //
        "x^3");
    check("Product(x, {{a,b}})", //
        "x^2");
    check("Product(f(x), {{}})", //
        "1");
  }

  @Test
  public void testProductStep() {
    check("Product(k, {k,1,n,2})", //
        "(2^(1+Floor(1/2*(-1+n)))*Gamma(3/2+Floor(1/2*(-1+n))))/Sqrt(Pi)");
    check("Product(k^2, {k,1,n,2})", //
        "(4^(1+Floor(1/2*(-1+n)))*Gamma(3/2+Floor(1/2*(-1+n)))^2)/Pi");
    // the closed form has to agree with the unrolled product 1*3*5*7 == 105
    check("Product(k, {k,1,7,2})", //
        "105");
    check("((2^(1+Floor(1/2*(-1+n)))*Gamma(3/2+Floor(1/2*(-1+n))))/Sqrt(Pi) /. n->7)", //
        "105");
    check("Product(f(k), {k,1,6,2})", //
        "f(1)*f(3)*f(5)");
  }

  /**
   * A zero factor does not make the product zero on its own: an empty range is the empty product
   * <code>1</code>.
   */
  @Test
  public void testProductEmptyRange() {
    check("Product(0, {i,1,0})", //
        "1");
    check("Product(0, {i,5,1})", //
        "1");
    check("Product(f(i), {i,1,0})", //
        "1");
    check("Product(0, {i,1,3})", //
        "0");
    check("Product(0, {i,1,n})", //
        "0^n");
  }

  @Test
  public void testProductZeroStep() {
    check("Product(i, {i,1,5,0})", //
        "Product(i,{i,1,5,0})");
  }

  @Test
  public void testProductListFactor() {
    check("Product({i,i^2}, {i,1,n})", //
        "{n!,(n!)^2}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testProductRationalFunctionGamma() {
    // Product(p(i), {i,a,n}) over the exact complex roots r of p: Gamma(n+1-r)/Gamma(a-r);
    // the constant Gammas of root pairs are combined by the reflection formula
    check("Product(1 + 1/(i + 1)^2, {i, 1, n})", //
        "(Gamma(2-I+n)*Gamma(2+I+n)*Sinh(Pi))/(2*Pi*Gamma(2+n)^2)");
    // compare with the explicit product for n == 5
    check(
        "Chop(N((Product(1 + 1/(i + 1)^2, {i, 1, n}) /. n -> 5) / Product(1 + 1/(i + 1)^2, {i, 1, 5}) - 1))", //
        "0");
    // only the bare iterator gives a factorial
    check("Product(2*k, {k, 1, n})", //
        "2^n*Gamma(1+n)");
    check("Product(2*k + 2, {k, 1, n})", //
        "2^n*Gamma(2+n)");
    check("Product(k, {k, 3, n})", //
        "n!/2");
    check("Product((i^2 + 1)/i^2, {i, 1, n})", //
        "(Gamma(1-I+n)*Gamma(1+I+n)*Sinh(Pi))/(Pi*Gamma(1+n)^2)");
    check("Pochhammer(2, n)", //
        "Pochhammer(2,n)");
    check("Pochhammer(3, n - 2)", //
        "Pochhammer(3,-2+n)");
    check("Product(i^2+1, {i, 1, n})", //
        "(Gamma(1-I+n)*Gamma(1+I+n)*Sinh(Pi))/Pi");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(i^2+1, {i, 1, n}) /. n -> 5) / Product(i^2+1, {i, 1, 5}) - 1))", //
        "0");
    // Gamma(1/2+z)*Gamma(1/2-z) == Pi/Cos(Pi*z)
    check("Product(i^2+i+1, {i, 0, n})", //
        "(Cosh(1/2*Sqrt(3)*Pi)*Gamma(3/2-I*1/2*Sqrt(3)+n)*Gamma(3/2+I*1/2*Sqrt(3)+n))/Pi");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(i^2+i+1, {i, 0, n}) /. n -> 5) / Product(i^2+i+1, {i, 0, 5}) - 1))", //
        "0");
    // real irrational roots
    check("Product(i^2-2, {i, 2, n})", //
        "(-Gamma(1-Sqrt(2)+n)*Gamma(1+Sqrt(2)+n)*Sin(Sqrt(2)*Pi))/(Sqrt(2)*Pi)");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(i^2-2, {i, 2, n}) /. n -> 5) / Product(i^2-2, {i, 2, 5}) - 1))", //
        "0");
    check("Product(i^2+4, {i, 1, n})", //
        "(Cosh(Pi)*Gamma(1-I*2+n)*Gamma(1+I*2+n)*Sinh(Pi))/Pi");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(i^2+4, {i, 1, n}) /. n -> 5) / Product(i^2+4, {i, 1, 5}) - 1))", //
        "0");
    check("Product(i^3+1, {i, 1, n})", //
        "(Cosh(1/2*Sqrt(3)*Pi)*Gamma(2+n)*Gamma(1/2-I*1/2*Sqrt(3)+n)*Gamma(1/2+I*1/2*Sqrt(\n"
            + "3)+n))/Pi");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(i^3+1, {i, 1, n}) /. n -> 5) / Product(i^3+1, {i, 1, 5}) - 1))", //
        "0");
    check("Product(2*i^2+2, {i, 1, n})", //
        "(2^n*Gamma(1-I+n)*Gamma(1+I+n)*Sinh(Pi))/Pi");
    // compare with the explicit product for n == 5
    check("Chop(N((Product(2*i^2+2, {i, 1, n}) /. n -> 5) / Product(2*i^2+2, {i, 1, 5}) - 1))", //
        "0");
    check("Product((i^2+1)/(i^2+4), {i, 1, n})", //
        "(Gamma(1-I+n)*Gamma(1+I+n)*Sech(Pi))/(Gamma(1-I*2+n)*Gamma(1+I*2+n))");
    // compare with the explicit product for n == 5
    check(
        "Chop(N((Product((i^2+1)/(i^2+4), {i, 1, n}) /. n -> 5) / Product((i^2+1)/(i^2+4), {i, 1, 5}) - 1))", //
        "0");
  }

  @Test
  public void testFactorWithPredicateOverNumericRange() {
    // the factor is evaluated for each value of the iterator, not once with a symbolic one, for
    // which EvenQ(k) is False
    check("Product(If(EvenQ(k), 5, 7), {k, 1, 5})", //
        "8575");
    check("Product(If(EvenQ(k), 5, 7), {k, 1, 2}, {m, 1, 3})", //
        "42875");
    check("w = {3, 4, 4}; Product(If(EvenQ(w[[k]]), z, 2), {k, 1, Length(w)})", //
        "2*z^2");
    // the factors of a product over numbers are multiplied out, not split and simplified
    check("Product((1 + z^k)^3/(1 - z^(3*k))^2, {k, 1, 12}) === "
        + "Times @@ Table((1 + z^k)^3/(1 - z^(3*k))^2, {k, 1, 12})", //
        "True");
  }

  /** Roots of the factors which contain parameters, and a symbolic lower bound. */
  @Test
  public void testProductParametricRoots() {
    check("Product(k^2+a,{k,1,n})", //
        "Pochhammer(1-I*Sqrt(a),n)*Pochhammer(1+I*Sqrt(a),n)");
    check("Product(k^2+1,{k,m,n})", //
        "Pochhammer(-I+m,1-m+n)*Pochhammer(I+m,1-m+n)");
    // the root sums agree: a Gamma quotient
    check("Product((k+a)*(k+b)/((k+c)*(k+a+b-c)),{k,1,Infinity})", //
        "(Gamma(1+a+b-c)*Gamma(1+c))/(Gamma(1+a)*Gamma(1+b))");
    // they differ by a symbolic amount: not Pochhammer(1+a,Infinity)
    check("Product((k+a)*(k+b)/((k+c)*(k+d)),{k,1,Infinity})", //
        "Product(((a+k)*(b+k))/((c+k)*(d+k)),{k,1,Infinity})");
    check("Product(1-x^2/(k+1/3)^2,{k,0,Infinity})", //
        "Gamma(1/3)^2/(Gamma(1/3-x)*Gamma(1/3+x))");
  }

  /** Irreducible factors p(k) == c*q(k+j) of the numerator and the denominator cancel. */
  @Test
  public void testProductShiftTelescoping() {
    check("Product(((k+2)^2+1)/(k^2+1),{k,1,n})", //
        "1/10*(2+2*n+n^2)*(5+4*n+n^2)");
    check("Product(((k+3)^2+2)/(k^2+2),{k,1,n})", //
        "1/198*(3+2*n+n^2)*(6+4*n+n^2)*(11+6*n+n^2)");
    // a shift of 1 together with linear factors
    check("Product((k^2+3*k+5)/(k^2+k+3)*(k+3)/(k+1),{k,0,n})", //
        "1/6*(2+n)*(3+n)*(5+3*n+n^2)");
    // a negative shift
    check("Product((k^2+1)/((k+2)^2+1),{k,1,n})", //
        "10/((2+2*n+n^2)*(5+4*n+n^2))");
    // over a symbolic lower bound linear factors cancel too
    check("Product((k+1)/(k+4),{k,m,n})", //
        "((1+m)*(2+m)*(3+m))/((2+n)*(3+n)*(4+n))");
  }

  /** Gamma, factorials, Pochhammer, Binomial and powers k^k of the index. */
  @Test
  public void testProductGammaTypeFactors() {
    check("Product(k!,{k,1,n})", //
        "BarnesG(2+n)");
    check("Product(Gamma(k),{k,1,n})", //
        "BarnesG(1+n)");
    check("Product((k+2)!,{k,1,n})", //
        "BarnesG(4+n)/2");
    check("Product(Gamma(n-k+1),{k,0,n})", //
        "BarnesG(2+n)");
    check("Product(Binomial(n,k),{k,0,n})", //
        "Gamma(1+n)^(1+n)/BarnesG(2+n)^2");
    check("Product(Binomial(k,2),{k,2,n})", //
        "2^(1-n)*Gamma(n)*Gamma(1+n)");
    check("Product(k^k,{k,3,n})", //
        "Hyperfactorial(n)/4");
    check("Product((k+1)^k,{k,1,n})", //
        "Hyperfactorial(1+n)/Gamma(2+n)");
    check("Product((k+2)^(2*k+1),{k,0,n})", //
        "Hyperfactorial(2+n)^2/Gamma(3+n)^3");
    // the base -1 is negative
    check("Product((k-2)^k,{k,1,n})", //
        "Product((-2+k)^k,{k,1,n})");
  }

  /** Finite q-Pochhammer products and products which telescope by doubling. */
  @Test
  public void testProductQPochhammerAndDoubling() {
    check("Product(1-q^k,{k,1,n})", //
        "QPochhammer(q,q,n)");
    check("Product(1-a*q^k,{k,0,n})", //
        "QPochhammer(a,q,1+n)");
    check("Product((1-q^k)^2,{k,1,n})", //
        "QPochhammer(q,q,n)^2");
    check("Product(1+x^(2^k),{k,0,n})", //
        "(-1+x^2^(1+n))/(-1+x)");
    check("Product(Cos(2^k*x),{k,0,n})", //
        "(Csc(x)*Sin(2^(1+n)*x))/2^(1+n)");
    check("Product(Cos(x/2^k),{k,1,n})", //
        "(Csc(x/2^n)*Sin(x))/2^n");
    check("Product(Cos(x/2^k),{k,1,Infinity})", //
        "Sin(x)/x");
    // the first factor is Cos(Pi) == Sin(2*Pi)/(2*Sin(Pi)), 0/0: no closed form
    check("Product(Cos(2^k*Pi/4),{k,2,n})", //
        "Product(Cos(Pi/2^(2-k)),{k,2,n})");
    // m(k) == x^(2^k) tends to 0
    check("Product(1+x^(2^k),{k,0,Infinity})", //
        "1/(1-x)");
    check("Product(1+(1/2)^(2^k),{k,0,Infinity})", //
        "2");
  }

  /**
   * Infinite products of rational functions which don't converge to a nonzero number: 0, or
   * Product::div and unevaluated if the partial products grow beyond every bound.
   */
  @Test
  public void testInfiniteProductDivergence() {
    check("Product((k+3)/(k+1),{k,1,Infinity})", //
        "Product((3+k)/(1+k),{k,1,Infinity})");
    check("Product((k+1)/(3*k+1),{k,1,Infinity})", //
        "0");
    check("Product(k^2/(k+1),{k,1,Infinity})", //
        "Product(k^2/(1+k),{k,1,Infinity})");
    // degree 5, no roots known: the sums of the roots decide
    check("Product((k^5+2)/(k^5+k^4+1),{k,1,Infinity})", //
        "0");
    check("Product((k^5+k^4+2)/(k^5+1),{k,1,Infinity})", //
        "Product((2+k^4+k^5)/(1+k^5),{k,1,Infinity})");
    // converges, but there is no closed form
    check("Product((k^5+2)/(k^5+k+1),{k,1,Infinity})", //
        "Product((2+k^5)/(1+k+k^5),{k,1,Infinity})");
    // a parameter, but the sums of the roots differ by -1 or 1
    check("Product((k+a)/(k+a+1),{k,1,Infinity})", //
        "0");
    check("Product((k+a+1)/(k+a),{k,1,Infinity})", //
        "Product((1+a+k)/(a+k),{k,1,Infinity})");
    // they differ by a-1, whose sign isn't known
    check("Product((k+a)/(k+1),{k,1,Infinity})", //
        "Product((a+k)/(1+k),{k,1,Infinity})");
  }

  @Test
  public void testNProductGeometricFactors() {
    // factors 1 + 6^-k: a far factor is an exact number of a million digits, a far logarithm is
    // below the noise of the working precision
    check("NProduct(1+1/6^k, {k, 1, Infinity})", //
        "1.20574");
    check("NProduct(1-2/7^k, {k, 1, Infinity})", //
        "0.680474");
    check("NSum(Log(1+1/6^k), {k, 1, Infinity})", //
        "0.187094");
  }

  @Test
  public void testNProductOptions() {
    // options besides the working precision leave the value alone
    check("NProduct(1+1/6^k, {k, 1, Infinity}, NProductFactors -> 20, WorkingPrecision -> 25)", //
        "1.205740884313623727756989");
    check("NProduct(1+1/6^k, {k, 1, 8}, NProductFactors -> 3)", //
        "1.20574");
    check("NProduct(1+1/6^k, {k, 1, 8}, x)", //
        "NProduct(1+1/6^k,{k,1,8},x)");
    // an unknown option or a non-list iterator: a message, the call stays
    check("Check(NProduct(1+1/6^k, {k, 1, Infinity}, opt -> 3), msg)", //
        "msg");
    check("Check(NProduct(1+1/6^k, {k, 1, 8}, x), msg)", //
        "msg");
    check("Check(NSum(1/(3^k+2), {k, 0, Infinity}, opt -> 3), msg)", //
        "msg");
    check("NSum(1/(3^k+2), {k, 0, Infinity}, NSumTerms -> 20)", //
        "0.676908");
    // Compiled is an option too; an option name can be a string
    check("NSum(1/(3^k+2), {k, 0, Infinity}, Compiled -> False)", //
        "0.676908");
    check("NProduct(1+1/6^k, {k, 1, Infinity}, Compiled -> False)", //
        "1.20574");
    check("Precision(NSum(1/(3^k+2), {k, 0, Infinity}, \"WorkingPrecision\" -> 25))", //
        "25");
    // the working precision at the precision limit of the terms
    check("Precision(NSum(1/(3^k+2), {k, 0, Infinity}, WorkingPrecision -> 246))", //
        "246");
    // an iterator is evaluated once
    check("i = 0; NSum(k, {k, 1, (i++) + 3}); i", //
        "1");
    // a number is no iterator of a numerical sum; an iterator beside options is checked too
    check("Check(NSum(1/k^2, {k, 1, 4}, 3), msg)", //
        "msg");
    check("Check(NProduct(1+1/6^k, x, WorkingPrecision -> 20), msg)", //
        "msg");
    // the value of an option is evaluated
    check("w = 20; NProduct(1+1/6^k, {k, 1, Infinity}, WorkingPrecision -> w + 5)", //
        "1.205740884313623727756989");
    check("w = 20; NSum(1/(2^k+1), {k, 0, Infinity}, WorkingPrecision -> w + 5)", //
        "1.26449978034844420919132");
  }

  @Test
  public void testInfiniteProductOfQFactors() {
    // a product of convergent q-factors is the product of their q-Pochhammer symbols
    check("Product((1 - y^k)*(1 + y^(3*k)), {k, 1, Infinity})", //
        "QPochhammer(y,y)*QPochhammer(-y^3,y^3)");
    check("Product((1 + (1/5)^k)*(1 - (1/7)^k), {k, 2, Infinity})", //
        "QPochhammer(-1/25,1/5)*QPochhammer(1/49,1/7)");
    // the factor of k == 0 is 0
    check("Product((1 + y^k)*(1 - y^(3*k)), {k, 0, Infinity})", //
        "0");
    // a symbolic number of factors may be 0, the empty product is 1
    check("Product((1 - y^k), {k, 0, n})", //
        "QPochhammer(1,y,1+n)");
    check("Product((1 - y^k), {k, 0, n}) /. n -> -1", //
        "1");
    // a factor which doesn't converge
    check("Product((1 + y^k)*(1 + 3^k), {k, 1, Infinity})", //
        "Product((1+3^k)*(1+y^k),{k,1,Infinity})");
  }
}
