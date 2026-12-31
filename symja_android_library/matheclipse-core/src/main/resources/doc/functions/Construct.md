## Construct

```
Construct(f, a1, a2, ...)
```

> gives `f(a1, a2, ...)`.

### Examples

```
>> Construct(g, 4, y)
g(4,y)

>> Construct(Times, 3, 5)
15
```

### Related terms 
[Apply](Apply.md), [Through](Through.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Construct](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L50)
