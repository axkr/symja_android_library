## TimeConstrained

```
TimeConstrained(expression, seconds)
```

> stop evaluation of `expression` if time measurement of the evaluation exceeds `seconds` and return `$Aborted`.
 
```
TimeConstrained(expression, seconds, default)
```

> return `default` instead of `$Aborted` if the evaluation exceeds `seconds`.

`seconds` may be a fraction: `TimeConstrained(expr, 0.3)` stops after 0.3 seconds. With `seconds` zero or negative the time is up before the evaluation begins: `expression` is not evaluated, and `default` or `$Aborted` is returned.

`CheckAbort(expr, failexpr, PropagateAborts -> False)` inside `expression` catches the end of the time limit: the limit is spent, and the evaluation goes on without it.

### Examples

```    
>> TimeConstrained(Pause(5), 2)
$Aborted

>> TimeConstrained(Pause(1); "Hello World", 10)
Hello World

>> TimeConstrained(Pause(5), 2, "test")
test

>> TimeConstrained(Print("never"), 0, "no time")
no time

>> TimeConstrained(r = CheckAbort(Pause(5), "stopped", PropagateAborts -> False); {r, 3}, 1)
{stopped,3}
```

### Related terms 
[Pause](Pause.md), [Timing](Timing.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TimeConstrained](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L3465)
