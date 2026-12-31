## Binomial

```
Binomial(n, k)
```

> returns the binomial coefficient of the 2 integers `n` and `k`

For negative integers `k` this function will return `0` no matter what value is the other argument `n`.

See:  
* [Wikipedia - Binomial coefficient](http://en.wikipedia.org/wiki/Binomial_coefficient)
* [Wikipedia - Combination](https://en.wikipedia.org/wiki/Combination)
* [John D. Cook - Binomial coefficients definition](https://www.johndcook.com/blog/binomial_coefficients/)
* [Kronenburg 2011 - The Binomial Coefficient for Negative Arguments](https://arxiv.org/pdf/1105.3689.pdf)
* [Fungrim - Factorials and binomial coefficients](http://fungrim.org/topic/Factorials_and_binomial_coefficients/)

### Examples

``` 
>> Binomial(4,2)
6
 
>> Binomial(5, 3)   
10   
```

The rows of Pascal's triangle: [OEIS - A007318](https://oeis.org/A007318)

```
>> Flatten(Table(Binomial(n, k), {n, 0, 7}, {k, 0, n}))
{1,1,1,1,2,1,1,3,3,1,1,4,6,4,1,1,5,10,10,5,1,1,6,15,20,15,6,1,1,7,21,35,35,21,7,
1}
```

The central binomial coefficients: [OEIS - A000984](https://oeis.org/A000984)

```
>> Table(Binomial(2*n, n), {n, 0, 12})
{1,2,6,20,70,252,924,3432,12870,48620,184756,705432,2704156}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Binomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L517) 
