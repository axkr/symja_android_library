## NorlundB

```
NorlundB(n, a)
NorlundB(n, a, x)
```

> gives the generalized Bernoulli (Norlund) numbers and polynomials, `n!` times the coefficients of `t^n` in `(t/(E^t-1))^a*E^(x*t)`.

See:
* [Wikipedia - Bernoulli polynomials of the second kind](https://en.wikipedia.org/wiki/Bernoulli_polynomials_of_the_second_kind)

### Examples

```
>> Table(NorlundB(n, a), {n, 0, 3})
{1,-a/2,-a/12+a^2/4,a^2/8-a^3/8}

>> NorlundB(3, 2, x)
-1/2+5/2*x-3*x^2+x^3

>> NorlundB(4, 1) == BernoulliB(4)
True
```

The numerators of the Nörlund numbers `NorlundB(n, n)` without their signs, for `n = 0, 1, 2, ...`: [OEIS - A002657](https://oeis.org/A002657)

```
>> Table(Numerator(Abs(NorlundB(n, n))), {n, 0, 9})
{1,1,5,9,251,475,19087,36799,1070017,2082753}
```

### Related terms
[BernoulliB](BernoulliB.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NorlundB](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegerSequenceFunctions.java#L435)
