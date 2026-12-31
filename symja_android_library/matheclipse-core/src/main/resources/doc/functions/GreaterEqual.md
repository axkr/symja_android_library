## GreaterEqual

```
GreaterEqual(x, y) 

x >= y
```

> checks if one value is greater than or equal to another. The result is `True` or `False` if this can be decided.

```
lhs >= rhs
```

> represents the inequality `lhs >= rhs`.
 
	
### Examples
 
```
>> x>=x
True

>> {GreaterEqual(), GreaterEqual(x), GreaterEqual(1)}
{True, True, True}
```






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GreaterEqual](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L3401) 
