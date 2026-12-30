## Monitor

```
Monitor(expr, mon)
```

> evaluates `expr` and returns its value. An interactive front end shows the current value of `mon` while `expr` is evaluated; without one `mon` isn't evaluated.

### Examples

```
>> Monitor(Table(Prime(k), {k, 5}), k)
{2,3,5,7,11}

>> Monitor(Sum(1/j^2, {j, 1, 4}), j)
205/144
```

### Related terms
[Echo](Echo.md), [Print](Print.md), [Reap](Reap.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Monitor](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L1999)
