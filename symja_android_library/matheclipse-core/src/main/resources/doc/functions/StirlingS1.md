## StirlingS1

```
StirlingS1(n, k)
```

> returns the Stirling numbers of the first kind. 
 
See
* [Wikipedia - Stirling numbers of the first kind](https://en.wikipedia.org/wiki/Stirling_numbers_of_the_first_kind)
* [Fungrim - Stirling numbers](http://fungrim.org/topic/Stirling_numbers/)

### Examples

```
>> StirlingS1(9, 6)
-4536
```

The rows of the triangle of the Stirling numbers of the first kind: [OEIS - A008275](https://oeis.org/A008275)

```
>> Flatten(Table(StirlingS1(n, k), {n, 1, 6}, {k, 1, n}))
{1,-1,1,2,-3,1,-6,11,-6,1,24,-50,35,-10,1,-120,274,-225,85,-15,1}
```

The number of permutations of `n + 1` elements with exactly two cycles: [OEIS - A000254](https://oeis.org/A000254)

```
>> Table(Abs(StirlingS1(n + 1, 2)), {n, 0, 12})
{0,1,3,11,50,274,1764,13068,109584,1026576,10628640,120543840,1486442880}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StirlingS1](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L8699) 
