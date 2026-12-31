## Abs

```
Abs(expr)
```

> returns the absolute value of a complex number, its distance from `0`.
  

See:
* [Wikipedia - Absolute value](http://en.wikipedia.org/wiki/Absolute_value)
 

### Examples

```
>> Abs(-3)
3
```

The derivative of `Abs` will not be evaluated because the system assumes `x` could be non-real:

```
>> D(Abs(x), x)
Abs'(x)
```

Use `RealAbs` to calculate the derivative:

```
>> D(RealAbs(x), x)
x/RealAbs(x)
```







### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Abs](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Arithmetic.java#L193) 

* [Rule definitions of Abs](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/rules/AbsRules.m) 
