## StirlingS2

```
StirlingS2(n, k)
```

> returns the Stirling numbers of the second kind. `StirlingS2(n,k)` is the number of ways of partitioning an `n`-element set into `k` non-empty subsets.
 
See 
* [Wikipedia - Stirling numbers of the second kind](http://en.wikipedia.org/wiki/Stirling_numbers_of_the_second_kind)
* [Fungrim - Stirling numbers](http://fungrim.org/topic/Stirling_numbers/)

### Examples

```
>> StirlingS2(10, 6)
22827
```

The rows of the triangle of the Stirling numbers of the second kind: [OEIS - A008277](https://oeis.org/A008277)

```
>> Flatten(Table(StirlingS2(n, k), {n, 1, 7}, {k, 1, n}))
{1,1,1,1,3,1,1,7,6,1,1,15,25,10,1,1,31,90,65,15,1,1,63,301,350,140,21,1}
```

The number of ways to divide a set of `n` elements into three nonempty subsets: [OEIS - A000392](https://oeis.org/A000392)

```
>> Table(StirlingS2(n, 3), {n, 0, 14})
{0,0,0,1,6,25,90,301,966,3025,9330,28501,86526,261625,788970}
```

The number of ways to rank `n` competitors when ties are possible: [OEIS - A000670](https://oeis.org/A000670)

```
>> Table(Sum(k!*StirlingS2(n, k), {k, 0, n}), {n, 0, 10})
{1,1,3,13,75,541,4683,47293,545835,7087261,102247563}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StirlingS2](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L8822) 
