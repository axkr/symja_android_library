## Nor

```
Nor(arg1, arg2, ...)
```

> implements the logical NOR function, the same as `Not(Or(arg1, arg2, ...))`. The arguments are evaluated from left to right, and the first one which is `True` ends the evaluation with the result `False`.
 
See 
* [Wikipedia - Logical NOR](https://en.wikipedia.org/wiki/Logical_NOR)

### Examples

```
>> Nor(False, False, False)
True
 
>> Nor(False, True, a)
False
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Nor](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L4938) 
