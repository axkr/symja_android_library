## Gather

```
Gather(list, test) 
```

> gathers leaves of `list` into sub lists of items that are the same according to `test`.


```
Gather(list) 
```

> gathers leaves of `list` into sub lists of items that are the same.


### Examples

The order of the items inside the sub lists is the same as in the original list.

``` 
>> Gather({1, 7, 3, 7, 2, 3, 9})
{{1},{7,7},{3,3},{2},{9}}

>> Gather({1/3, 2/6, 1/9})
{{1/3,1/3},{1/9}}
```

An element goes into the first sub list whose first element it matches:

```
>> Gather({1,2,3,4,5,6,8}, Abs(#1-#2)<=1&)
{{1,2},{3,4},{5,6},{8}}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Gather](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L5090)
