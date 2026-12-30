## SubsetMap

```
SubsetMap(f, list, positions)
```

> applies `f` to the list of the elements at `positions` and puts the elements of the result back at these positions.

```
SubsetMap(f, positions)[list]
```

> is the operator form.

`f` must give a list of the same length. The positions are written as for `Part`: `{i, j, ...}`, `i;;j` or a specification for every level.

### Examples

```
>> SubsetMap(Reverse, {p, q, r, s, t}, {2, 4})
{p,s,r,q,t}

>> SubsetMap(Sort, {5, 1, 4, 2, 3}, 1 ;; 3)
{1,4,5,2,3}

>> SubsetMap(Reverse, {{1, 2}, {3, 4}, {5, 6}}, {All, 2})
{{1,6},{3,4},{5,2}}

>> SubsetMap(Reverse, {2, 3})[{p, q, r, s}]
{p,r,q,s}
```

### Related terms
[MapAt](MapAt.md), [Map](Map.md), [ReplacePart](ReplacePart.md), [Part](Part.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SubsetMap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L4762)
