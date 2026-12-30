## SquareFreeQ

```
SquareFreeQ(n)
```

> returns `True` if `n` is a square free integer number or a square free univariate polynomial.

See
* [Wikipedia - Square-free polynomial](https://en.wikipedia.org/wiki/Square-free_polynomial)


### Examples

```
>> SquareFreeQ(9)
False

>> SquareFreeQ(105)
True
```

With `GaussianIntegers -> True` the number is factored over the Gaussian integers, where `2` is `-I*(1+I)^2`:

```
>> SquareFreeQ(10, GaussianIntegers->True)
False
```

The numbers which are not divisible by a square greater than `1`: [OEIS - A005117](https://oeis.org/A005117)

```
>> Pick(Range(30), Map(SquareFreeQ, Range(30)))
{1,2,3,5,6,7,10,11,13,14,15,17,19,21,22,23,26,29,30}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SquareFreeQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L7978)
