## ArrayComponents

```
ArrayComponents(array)
```

> replaces the elements of `array` by the numbers `1, 2, 3, ...` in the order of their first occurrence; equal elements get the same number and `0` stays `0`.

```
ArrayComponents(array, level)
```

> labels the elements at the given level as whole units.

```
ArrayComponents(array, level, rules)
```

> gives the elements in `rules` a fixed label; their integer labels are not used for other elements.

### Examples

```
>> ArrayComponents({x, y, x, 0, z, y})
{1,2,1,0,3,2}

>> ArrayComponents({{a, b}, {a, b}, {c}}, 1)
{1,1,2}

>> ArrayComponents({p, q, r, p}, 1, {q -> 1})
{2,1,3,2}
```

### Related terms 
[DeleteDuplicates](DeleteDuplicates.md), [Tally](Tally.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ArrayComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ArrayFilterFunctions.java#L498)
