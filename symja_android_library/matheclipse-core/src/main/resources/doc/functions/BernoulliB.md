## BernoulliB

```
BernoulliB(expr)
```

> computes the Bernoulli number of the first kind.

```
BernoulliB(n, expr)
```

> computes the Bernoulli polynomial.

See:  
* [Wikipedia - Bernoulli number](http://en.wikipedia.org/wiki/Bernoulli_number)
* [Fungrim - Bernoulli numbers and polynomials](http://fungrim.org/topic/Bernoulli_numbers_and_polynomials/)



### Examples

```
>> BernoulliB(42) 
1520097643918070802691/1806
```

The numerators of the Bernoulli numbers: [OEIS - A027641](https://oeis.org/A027641)

```
>> Table(Numerator(BernoulliB(n)), {n, 0, 20})
{1,-1,1,0,-1,0,1,0,-1,0,5,0,-691,0,7,0,-3617,0,43867,0,-174611}
```

The denominators of the Bernoulli numbers: [OEIS - A027642](https://oeis.org/A027642)

```
>> Table(Denominator(BernoulliB(n)), {n, 0, 20})
{1,2,6,1,30,1,42,1,30,1,66,1,2730,1,6,1,510,1,798,1,330}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of BernoulliB](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L311) 
