## MapAt

```
MapAt(f, expr, n)
```

> replaces the `n`-th element `e` of `expr` by `f(e)`. With a negative `n` the last element is number `-1`.
	
```
MapAt(f, expr, {i, j, ...})
```

> does the same for a nested element: the `j`-th element of the `i`-th one, and so on.

```
MapAt(f, pos)
```

> is the operator form: `MapAt(f, pos)[expr]` is the same as `MapAt(f, expr, pos)`.

### Examples

Map function `f` to the second element of a simple flat list:

```
>> MapAt(f, {a, b, c}, 2)
{a,f(b),c}
```

Above, we specified a simple integer value `2`. In general, the expression can be an arbitrary vector.

Using `MapAt` with `Function(0)`, we can zero a value or values in a vector:

```
>> MapAt(0&, {{0, 1}, {1, 0}}, {2, 1})
{{0,1},{0,0}}
```

Use the operator form of `MapAt`:

```
>> MapAt(f, -1)[{a, b, c}] 
{a,b,f(c)}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MapAt](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StructureFunctions.java#L1355) 
