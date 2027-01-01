## Sum

```
Sum(expr, {i, imin, imax})
```

> evaluates the discrete sum of `expr` with `i` ranging from `imin` to `imax`.

```
Sum(expr, {i, imax})
```

> same as `Sum(expr, {i, 1, imax})`. 
      
```
Sum(expr, {i, imin, imax, di})
```

> `i` ranges from `imin` to `imax` in steps of `di`.

```
Sum(expr, {i, {e1, e2, ...}})
```

> `i` takes each of the values `e1, e2, ...` in turn.

```
Sum(expr, {{e1, e2, ...}})
```

> adds one copy of `expr` for each element of the list, without assigning the elements to a
> variable; only the number of elements matters.

```
Sum(expr, i)
```

> the indefinite sum, an expression whose difference in `i` is `expr`.

```
Sum(expr, {i, imin, imax}, {j, jmin, jmax}, ...)
```

> evaluates `expr` as a multiple sum, with `{i, ...}, {j, ...}, ...` being in outermost-to-innermost order.

```
Sum(expr, iterator, Method->"Polynomial" | "Geometric" | "Gosper" | "Zeilberger")
```

> computes the sum with the named algorithm alone, instead of trying all of them in turn. There can only be one iterator, with finite bounds and a step of `1`.

`Sum` finds a closed form for polynomial summands with Faulhaber's formula, for geometric and
hypergeometric summands with Gosper's algorithm, and for rational summands by splitting them into
partial fractions and summing each part with `PolyGamma` or `HarmonicNumber`. A terminating
hypergeometric series is summed by the classical summation theorems, and a summand which is also
hypergeometric in the upper bound by Zeilberger's algorithm, if the recurrence it finds in the
bound has the first order, or the second or third order with hypergeometric solutions that give
the sum (Petkovšek's algorithm Hyper). An iterator whose
step differs from `1` is reindexed onto a step of `1` before any of that is tried.

See
* [Wikipedia - Summation](https://en.wikipedia.org/wiki/Summation)
* [Wikipedia - Faulhaber's formula](https://en.wikipedia.org/wiki/Faulhaber%27s_formula)
* [Wikipedia - Generalized hypergeometric function, summation theorems](https://en.wikipedia.org/wiki/Generalized_hypergeometric_function)
* [Wikipedia - Gosper's algorithm](https://en.wikipedia.org/wiki/Gosper%27s_algorithm)
* [Wikipedia - Wilf-Zeilberger pair](https://en.wikipedia.org/wiki/Wilf%E2%80%93Zeilberger_pair)
* [Wikipedia - Holonomic function](https://en.wikipedia.org/wiki/Holonomic_function)
* [Wikipedia - Digamma function](https://en.wikipedia.org/wiki/Digamma_function)

### Examples

```
>> Sum(k, {k, 1, 10})    
55    
```

Double sum:   

```
>> Sum(i * j, {i, 1, 10}, {j, 1, 10})    
3025    

>> Table(Sum(i * j, {i, 0, n}, {j, 0, n}), {n, 0, 4})
{0,1,9,36,100}
```

Symbolic sums are evaluated: 

```
>> Sum(k, {k, 1, n})    
1/2*n*(1+n)

>> Sum(k, {k, n, 2*n})  
3/2*n*(1+n)

>> Sum(Cosh(k*y), {k, 1, n})
-1+Cosh(1/2*n*y)*Csch(y/2)*Sinh(1/2*(1+n)*y)

>> Sum(ArcTan(k+1)-ArcTan(k), {k, 1, n})
-Pi/4+ArcTan(1+n)

>> Sum(k, {k, I, I + 1})    
1+I*2   

>> Sum(1 / k ^ 2, {k, 1, n})    
HarmonicNumber(n, 2)    
```

Verify algebraic identities:   
 
```
>> Simplify(Sum(x ^ 2, {x, 1, y}) - y * (y + 1) * (2 * y + 1) / 6)   
0     
```
 
Terminating hypergeometric series are summed by the classical summation theorems of Chu-Vandermonde, Pfaff-Saalschuetz, Dixon, Watson, Whipple, Bailey and Dougall:

```
>> Sum(Binomial(n,k)^2, {k, 0, n})
(2*n)!/(n!)^2

>> Sum((-1)^k*Binomial(2*n,n+k)^3, {k, -n, n})
(3*n)!/(n!)^3

>> Sum(Pochhammer(-n,k)*Pochhammer(a,k)*Pochhammer(b,k)/(Pochhammer(c,k)*Pochhammer(1+a+b-c-n,k)*k!), {k, 0, n})
(Pochhammer(-a+c,n)*Pochhammer(-b+c,n))/(Pochhammer(c,n)*Pochhammer(-a-b+c,n))
```

A sum whose summand is also hypergeometric in the upper bound satisfies a recurrence in the bound, which Zeilberger's algorithm finds. A recurrence of first order gives a closed form, and a recurrence of second or third order does if the sum is a linear combination of its hypergeometric solutions, which Petkovšek's algorithm Hyper finds:

```
>> Sum(k*Binomial(n,k)^2, {k, 0, n})
(2*n)!/(2*(-1+n)!*n!)

>> Sum(Binomial(n+k,k)/2^k, {k, 0, n})
2^n

>> Sum(Binomial(n-k,k)*2^k, {k, 0, n})
(-1)^n/3+2/3*2^n
```

Hypergeometric solutions with quadratic irrational ratios like `(1+Sqrt(5))/2` or `(1+Sqrt(1+4*a))/2` are found too; powers of the golden ratio are written with `Fibonacci` and `LucasL`:

```
>> Sum(Binomial(n-k,k), {k, 0, n})
Fibonacci(1+n)

>> Sum(Binomial(n,2*k)*2^k, {k, 0, n})
1/2*((1-Sqrt(2))^n+(1+Sqrt(2))^n)

>> Sum(Binomial(n-k,k)*a^k, {k, 0, n})
(-(1-Sqrt(1+4*a))^(1+n)+(1+Sqrt(1+4*a))^(1+n))/(2^(1+n)*Sqrt(1+4*a))
```

A parameter which takes only integer values, like the lower argument of `Binomial`, is treated as an integer. The closed form holds for `m >= 0`:

```
>> Sum(Binomial(n-k,k)*Binomial(n-2*k,m)*(-1/4)^k, {k, 0, n})
ConditionalExpression(2^(m-n)*Binomial(1+m+n,-m+n),m>=0)
```

Infinite sums:  
  
```
>> Sum(1 / 2 ^ i, {i, 1, Infinity})    
1    
  
>> Sum(1 / k ^ 2, {k, 1, Infinity})    
Pi^2/6   

>> Sum((-1)^k/(k^2+9), {k, 0, Infinity})
1/18*(1+3*Pi*Csch(3*Pi))

>> Sum(x^k*Sum(y^l,{l,0,4}),{k,0,4})    
1+y+y^2+y^3+y^4+x*(1+y+y^2+y^3+y^4)+x^2*(1+y+y^2+y^3+y^4)+x^3*(1+y+y^2+y^3+y^4)+x^4*(1+y+y^2+y^3+y^4)

>> Sum(2^(-i), {i, 1, Infinity})    
1    
 
>> Sum(i / Log(i), {i, 1, Infinity})    
Sum(i/Log(i),{i,1,Infinity})    

>> Sum(Cos(Pi i), {i, 1, Infinity})    
Sum(Cos(i*Pi),{i,1,Infinity})  
```

Series with harmonic numbers, series over `E^(2*Pi*n)-1` and convolutions of binomials:

```
>> Sum((-1)^(k+1)*HarmonicNumber(k)/k^2, {k,1,Infinity})
5/8*Zeta(3)

>> Sum(n^7/(E^(2*Pi*n)-1), {n,1,Infinity})
-1/480+3/655360*Gamma(1/4)^16/Pi^12

>> Sum(Binomial(2*k,k)*Binomial(2*(n-k),n-k), {k,0,n})
4^n
```

Non-integer bounds:

```
>> Sum(i, {i, 1, 2.5})
3

>> Sum(i, {i, 1.1, 2.5})
3.2

>> Sum(k, {k, I, I+1.5})
Less: Invalid comparison with (1.5+I*1.0) attempted.
LessEqual: Invalid comparison with I attempted.
LessEqual: Invalid comparison with 1+I attempted.
LessEqual: Invalid comparison with 2+I attempted.
1+I*2
```

Infinite sums with a quadratic exponent are theta functions, and sums with a periodic factor are split into residue classes:

```
>> Sum(q^(k^2), {k, -Infinity, Infinity})
EllipticTheta(3,0,q)

>> Sum((-1)^Floor(k/2)/k^2, {k, 1, Infinity})
Catalan-Pi^2/48

>> Sum(Mod(k, 3)*x^k, {k, 0, Infinity})
(-x-2*x^2)/(-1+x^3)
```

Sum over the elements of a list:

```
>> Sum(k^2, {k, {2, 3, 5}})
38
```

A list in place of the whole iterator adds one copy of the summand per element:

```
>> Sum(x, {{a, b, c}})
3*x
```

A summand which is a rational function is split into partial fractions:

```
>> Sum(1/(i+a), {i, 1, n})
-PolyGamma(0,1+a)+PolyGamma(0,1+a+n)

>> Sum(1/(i^2+i*x), {i, 1, Infinity})
(EulerGamma+PolyGamma(0,1+x))/x
```

Periodic factors such as `KroneckerSymbol`, `JacobiSymbol`, `DirichletCharacter` and `GCD`:

```
>> Sum(KroneckerSymbol(5, k)/k^2, {k, 1, Infinity})
4/25*Pi^2/Sqrt(5)

>> Sum(GCD(k, 4)/k^2, {k, 1, Infinity})
11/48*Pi^2
```

Sums with hyperbolic functions and the logarithm of an infinite product:

```
>> Sum(1/(k^3*(E^(2*Pi*k)-1)), {k, 1, Infinity})
7/360*Pi^3-Zeta(3)/2

>> Sum(1/(k*(2^k-1)), {k, 1, Infinity})
-Log(QPochhammer(1/2,1/2))
```

An iterator with a step:

```
>> Sum(k, {k, 1, n, 2})
(1+Floor(1/2*(-1+n)))^2
```

The summand may be a list:

```
>> Sum({i, i^2}, {i, 1, n})
{1/2*n*(1+n),1/6*n*(1+n)*(1+2*n)}
```

A series with double factorials, Fibonacci or Lucas numbers is summed in terms of powers and `Gamma`:

```
>> Sum(LucasL(2*k)*x^k/k!, {k, 0, Infinity})
E^(1/2*(3-Sqrt(5))*x)+E^(1/2*(3+Sqrt(5))*x)

>> Sum((-1)^k/((2*k-1)!!*(2*k+1)!!), {k, 1, Infinity})
-1/2*Pi*StruveH(1,1)
```

The sums of `k^k` for `k` from `1` to `n`: [OEIS - A001923](https://oeis.org/A001923)

```
>> Table(Sum(k^k, {k, 1, n}), {n, 1, 8})
{1,5,32,288,3413,50069,873612,17650828}
```

### Options

* `Assumptions`: the assumptions for the evaluation, `$Assumptions` by default.
* `GenerateConditions->True` returns a `ConditionalExpression` with the conditions of the closed form.
* `Method` names the algorithm.
* `Regularization` names the regularization of a divergent sum, such as `"Abel"`.
* `VerifyConvergence->False` skips the convergence test.

A value stored with `SetOptions(Sum, ...)` holds for the calls you write; an option in the call takes
precedence. The sums other functions compute internally keep the default options.

```
>> Sum(k, {k, 1, n}, GenerateConditions->True)
ConditionalExpression(1/2*n*(1+n),n∈Integers&&n>=1)
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Sum](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Sum.java#L54)

* [Rule definitions of Sum](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rule_sets/SumRules.m)
