## Insert

```
Insert(list, elem, n)
```

> inserts an element at a specified position in a list: `elem` is the `n`-th element of the result. A negative `n` counts from the end of the result, so `-1` appends `elem`.

### Examples

```
>> Insert({a,b,c,d,e}, x, 3)
{a,b,x,c,d,e}
    
>> Insert({a,b,c,d,e}, x, -2)
{a,b,c,d,x,e}
```
 






### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Insert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L5496) 
