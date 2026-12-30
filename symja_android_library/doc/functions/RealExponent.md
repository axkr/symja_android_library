## RealExponent

```
RealExponent(x)
```

> gives `Log(10, Abs(x))` as a machine number; `-Infinity` for `0`.

```
RealExponent(x, b)
```

> uses the base `b`.

### Examples

```
>> RealExponent(-0.001)
-3.0

>> RealExponent(8, 2)
3.0

>> RealExponent(0)
-Infinity
```

### Related terms 
[Log](Log.md), `MantissaExponent`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RealExponent](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/NumberSequenceFunctions.java#L288)
