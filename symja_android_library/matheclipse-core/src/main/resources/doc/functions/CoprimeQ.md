## CoprimeQ
```
CoprimeQ(x, y)
```

> tests whether `x` and `y` are coprime by computing their greatest common divisor. More than two arguments have to be coprime in pairs.

With a complex argument the numbers are Gaussian integers. The option `GaussianIntegers->True` says so for integers, which doesn't change the result: integers without a common integer factor have no common Gaussian factor.

See:
* [Wikipedia - Coprime](http://en.wikipedia.org/wiki/Coprime)

### Examples
```
>> CoprimeQ(7, 9)
True
>> CoprimeQ(-4, 9)
True
>> CoprimeQ(12, 15)
False 
>> CoprimeQ(2, 3, 5)
True
>> CoprimeQ(2, 4, 5)
False
>> CoprimeQ(5, 2+I)
False
```

The numbers which have no common factor with `10`: [OEIS - A045572](https://oeis.org/A045572)

```
>> Select(Range(50), CoprimeQ(#, 10) &)
{1,3,7,9,11,13,17,19,21,23,27,29,31,33,37,39,41,43,47,49}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CoprimeQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberTheory.java#L2050)
