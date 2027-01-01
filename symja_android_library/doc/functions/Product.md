## Product

```
Product(expr, {i, imin, imax})
```

> evaluates the discrete product of `expr` with `i` ranging from `imin` to `imax`.

```
Product(expr, {i, imin, imax, di})
```

> `i` ranges from `imin` to `imax` in steps of `di`.

```
Product(expr, {i, {e1, e2, ...}})
```

> `i` takes each of the values `e1, e2, ...` in turn.

```
Product(expr, {{e1, e2, ...}})
```

> multiplies one copy of `expr` per element of the list, without assigning the elements to a
> variable; only the number of elements matters.

```
Product(expr, {i, imin, imax}, {j, jmin, jmax}, ...)
```

> evaluates `expr` as a multiple product, with `{i, ...}, {j, ...}, ...` being in outermost-to-innermost order.
		
See
* [Wikipedia - Multiplication - Capital_pi_notation](https://en.wikipedia.org/wiki/Multiplication#Capital_pi_notation)

### Examples

```
>> Product(k, {k, 1, 10})
3628800

>> Product(x, {{a, b, c}})
x^3
 
>> 10!
3628800
 
>> Product(x^k, {k, 2, 20, 2})
x^110
 
>> Product(2 ^ i, {i, 1, n})
2^(1/2*n*(1+n))
```

Symbolic products involving the factorial are evaluated:

```
>> Product(k, {k, 3, n})
n! / 2
```

Evaluate the `n`th primorial:

```
>> primorial(0) = 1;
>> primorial(n_Integer) := Product(Prime(k), {k, 1, n});
>> primorial(12)
7420738134810
```

A rational factor is split over the roots of its numerator and denominator into `Gamma` or `Pochhammer`
factors; roots with parameters and a symbolic lower bound give `Pochhammer`:

```
>> Product(1+1/(i+1)^2, {i, 1, n})
(Gamma(2-I+n)*Gamma(2+I+n)*Sinh(Pi))/(2*Pi*Gamma(2+n)^2)

>> Product(k^2+a, {k, 1, n})
Pochhammer(1-I*Sqrt(a),n)*Pochhammer(1+I*Sqrt(a),n)
```

Factors of the numerator and the denominator which differ by a shift of the index cancel:

```
>> Product(((k+2)^2+1)/(k^2+1), {k, 1, n})
1/10*(2+2*n+n^2)*(5+4*n+n^2)

>> Product((k+1)/(k+4), {k, m, n})
((1+m)*(2+m)*(3+m))/((2+n)*(3+n)*(4+n))
```

Products of `Gamma`, factorials, `Binomial` and `k^k` give `BarnesG` and `Hyperfactorial`; products of
`1-a*q^k` give `QPochhammer`:

```
>> Product(k!, {k, 1, n})
BarnesG(2+n)

>> Product(k^k, {k, 3, n})
Hyperfactorial(n)/4

>> Product(1-a*q^k, {k, 0, n})
QPochhammer(a,q,1+n)

>> Product(Cos(x/2^k), {k, 1, Infinity})
Sin(x)/x
```

An infinite product of a rational function converges to a nonzero value if the degrees, the leading
coefficients and the sums of the roots of the numerator and the denominator agree. Otherwise it is `0`, or
it grows beyond every bound: then the message `Product::div` is printed and the product stays unevaluated:

```
>> Product(1-4*x^2/(2*k-1)^2, {k, 1, Infinity})
Cos(Pi*x)

>> Product((k+1)/(k+3), {k, 1, Infinity})
0

>> Product((k+3)/(k+1), {k, 1, Infinity})
Product((3+k)/(1+k),{k,1,Infinity})
```

The factors may have the index in the base and in the exponent:

```
>> Product((1+1/k)^k, {k, 1, n})
(1+n)^(1+n)/Gamma(2+n)

>> Product((k/(k+1))^k, {k, 1, Infinity})
0
```

The products of `2^k + 1` for `k` from `1` to `n`; the first one is the empty product: [OEIS - A028362](https://oeis.org/A028362)

```
>> Table(Product(2^k + 1, {k, 1, n}), {n, 0, 8})
{1,3,15,135,2295,75735,4922775,635037975,163204759575}
```

### Options

* `Assumptions`: the assumptions for the evaluation, `$Assumptions` by default.
* `GenerateConditions->True` returns a `ConditionalExpression` with the conditions of the closed form.
* `Method` names the algorithm.
* `Regularization` names the regularization of a divergent product, such as `"Abel"`.
* `VerifyConvergence->False` skips the convergence test.

A value stored with `SetOptions(Product, ...)` holds for the calls you write; an option in the call takes
precedence. The products other functions compute internally keep the default options.

```
>> Product(4, {k, 1, n}, GenerateConditions->True)
ConditionalExpression(4^n,n∈Integers&&n>=1)
```

### Implementation status

* &#x1F9EA; - experimental

### Github

* [Implementation of Product](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Product.java#L34)

* [Rule definitions of Product](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rule_sets/ProductRules.m)
