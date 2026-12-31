## RootOfUnityQ

```
RootOfUnityQ(z)
```

> gives `True` if the exact number `z` is a root of unity, i.e. if its minimal polynomial is a cyclotomic polynomial.

A machine number gives `False`.

### Examples

```
>> RootOfUnityQ(Exp(2*Pi*I/7))
True

>> RootOfUnityQ((3 + 4*I)/5)
False
```

### Related terms 
`MinimalPolynomial`, [Cyclotomic](Cyclotomic.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RootOfUnityQ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L339)
