## Delete

```
Delete(expr, n)
```
      
> deletes an element at a given position: the `n`-th element of `expr`, or the `n`-th element from its end for a negative `n`.

```
Delete(expr, {m,n, ...})
```

> deletes the element at position `{m, n, ...}`.

### Examples

```
>> Delete({a, b, c, d}, 3)
{a,b,d}

>> Delete({a, b, c, d}, -2)
{a,b,d}
```
 






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Delete](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L3141) 
