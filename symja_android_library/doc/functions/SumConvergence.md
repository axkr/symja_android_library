## SumConvergence

```
SumConvergence(f, n)
```

> gives `True` if `Sum(f, {n, n0, Infinity})` converges and `False` if it diverges.

Rational functions, alternating terms `(-1)^n r(n)`, and the ratio test decide.

### Examples

```
>> SumConvergence(1/n^2, n)
True

>> SumConvergence((-1)^n/n, n)
True

>> SumConvergence(2^n/n!, n)
True

>> SumConvergence(x^n, n)
Abs(x)<1

>> SumConvergence(1/n^p, n)
Re(p)>1
```

### Related terms 
[Sum](Sum.md), [Limit](Limit.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SumConvergence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/SumConvergence.java#L48)
