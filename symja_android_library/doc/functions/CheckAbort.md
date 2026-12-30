## CheckAbort

```
CheckAbort(expr, failure-expr)
```

> evaluates `expr`, and returns the result, unless `Abort` was called during the evaluation, in which case `failure-expr` will be returned.

```
CheckAbort(expr, failure-expr, PropagateAborts -> False)
```

> also catches the end of an enclosing `TimeConstrained`: its time limit is spent, and the evaluation goes on without it. With `PropagateAborts -> True` the abort goes on after `failure-expr` was evaluated.

### Examples
 
```
>> CheckAbort(Abort(); -1, 41) + 1 
42

>> CheckAbort(abc; -1, 41) + 1
0
```

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of CheckAbort](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/Programming.java#L612)
