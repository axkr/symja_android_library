## Check

```
Check(expr, failure)
```

> evaluates an expression and returns a fallback if messages are generated: the result is `failure` in this case and the value of `expr` otherwise.

### Examples
 
```
>> Check(2^(3), err)
8
```

`0^(-42)` prints message: "Power: Infinite expression 1/0^42 encountered."

```
>> Check(0^(-42), failure)
failure
```






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Check](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L464) 
