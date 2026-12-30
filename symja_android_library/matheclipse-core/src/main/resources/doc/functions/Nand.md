## Nand

```
Nand(arg1, arg2, ...)
```

> implements the logical NAND function, the same as `Not(And(arg1, arg2, ...))`. The arguments are evaluated from left to right, and the first one which is `False` ends the evaluation with the result `True`.

See 
* [Wikipedia - Sheffer stroke](https://en.wikipedia.org/wiki/Sheffer_stroke)
 
### Examples

```
>> Nand(True, True, True)
False
 
>> Nand(True, False, a)
True
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Nand](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L3567) 
