## SquaresR

```
SquaresR(k, intNumber)
```

> returns the number of ways to write `intNumber` as an ordered sum of `k` squares of integers. The order of the squares and the signs of the integers count.

See
* [Wikipedia - Sum of squares function](https://en.wikipedia.org/wiki/Sum_of_squares_function)
* [Wikipedia - Sum of two quares function](https://en.wikipedia.org/wiki/Sum_of_two_squares_theorem)

### Examples

```
>> SquaresR(8, 30)
395136

>> Table(SquaresR(2, n), {n, 0, 10})
{1,4,4,0,4,8,0,0,4,4,8}
```

The number of ways to write `n = 0, 1, 2, ...` as a sum of four squares: [OEIS - A000118](https://oeis.org/A000118)

```
>> Map(SquaresR(4, #) &, Range(0, 14))
{1,8,24,32,24,48,96,64,24,104,144,96,96,112,192}
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SquaresR](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L8238)
