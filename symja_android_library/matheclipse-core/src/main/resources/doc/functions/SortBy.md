## SortBy

```
SortBy(list, f) 
```

> sorts `list` (or the elements of any other expression) according to canonical ordering of the keys that are extracted from the `list`'s elements using `f`. Chunks of leaves that appear the same under `f` are sorted according to their natural order (without applying `f`).
 
```
SortBy(list, {f1, f2, ...}) 
```

> sorts by the values of `f1`; elements with the same value of `f1` are sorted by `f2` and so on. Elements with the same values of all functions stay in the order of `list`.

```
SortBy(f)
```

> creates an operator function that, when applied, sorts by `f`.
 
### Examples
    
```
>> SortBy({{5, 1}, {10, -1}}, Last)
{{10,-1},{5,1}}

>> SortBy(Total)[{{5, 1}, {10, -9}}] 
{{10,-9},{5,1}}

>> SortBy({{2,7},{1,4},{2,3}}, {First,Last}) 
{{1,4},{2,3},{2,7}}

>> SortBy({{2,7},{1,4},{2,3}}, {First}) 
{{1,4},{2,7},{2,3}}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SortBy](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StructureFunctions.java#L2670)
