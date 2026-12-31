## Factorial

```
Factorial(n)

n!
```

> returns the factorial number of the integer `n`

See 
* [Wikipedia - Factorial](https://en.wikipedia.org/wiki/Factorial)
* [Fungrim - Factorials and binomial coefficients](http://fungrim.org/topic/Factorials_and_binomial_coefficients/)

### Examples

```
>> Factorial(3)
6

>> 4!
24 

>> 10.5!
1.1899423083962249E7

>> !a! //FullForm
Not(Factorial(a))
```

The factorials for `n = 0, 1, 2, ...`: [OEIS - A000142](https://oeis.org/A000142)

```
>> Table(n!, {n, 0, 14})
{1,1,2,6,24,120,720,5040,40320,362880,3628800,39916800,479001600,6227020800,
87178291200}
```

The numbers `n` for which `n! + 1` is prime: [OEIS - A002981](https://oeis.org/A002981)

```
>> Select(Range(0, 45), PrimeQ(#! + 1) &)
{0,1,2,3,11,27,37,41}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Factorial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L3275) 
