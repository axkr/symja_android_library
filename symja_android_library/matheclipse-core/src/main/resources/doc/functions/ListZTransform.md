## ListZTransform

```
ListZTransform({a0, a1, ...}, z)
```

> gives the Z transform `Sum(a_k z^-k)` of a list.

```
ListZTransform(list, z, n)
```

> gives `Sum(a_k z^-(k+n))`.

### Examples

```
>> ListZTransform({1, 2, 3}, z)
1+3/z^2+2/z

>> ListZTransform({a, b}, z, 2)
b/z^3+a/z^2
```

### Related terms 
[ZTransform](ZTransform.md), [ListConvolve](ListConvolve.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ListZTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IntegralTransformFunctions.java#L1125)
