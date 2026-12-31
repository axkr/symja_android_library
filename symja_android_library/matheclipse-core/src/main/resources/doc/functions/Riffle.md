## Riffle

```
Riffle(list1, list2)
```

> insert elements of `list2` between the elements of `list1`.

```
Riffle(list, x, {imin, imax, n})
```

> insert `x` at the positions `imin, imin+n, imin+2*n, ...` up to `imax` of the result. Negative positions count from the end of the result. The elements of a list `x` are inserted cyclically. `{2, -2, 2}` is the two argument form.
 

### Examples

```
>> Riffle({a, b, c}, x)
{a,x,b,x,c}

>> Riffle({a, b, c}, {x, y, z})
{a,x,b,y,c,z}

>> Riffle({a, b, c}, x, {2, -1, 2})
{a,x,b,x,c,x}
```

The positive integers with zeros between them: [OEIS - A027656](https://oeis.org/A027656)

```
>> Riffle(Range(10), 0)
{1,0,2,0,3,0,4,0,5,0,6,0,7,0,8,0,9,0,10}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Riffle](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListFunctions.java#L8997)
