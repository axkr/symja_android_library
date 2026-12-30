## BooleanVariables

```
BooleanVariables(logical-expr)
```

> collects the variables of the logical expression `logical-expr` in a list.

### Examples

```
>> BooleanVariables(Xor(p,q,r))
{p,q,r}
```

### Related terms 
[Variables](Variables.md)






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of BooleanVariables](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L1606) 
