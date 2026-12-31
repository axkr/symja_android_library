## Shallow

```
Shallow(expr)
```

> shows the first 3 levels of `expr` with at most 10 arguments in each part; a deeper part, or the arguments left out, are shown as `<<n>>`.

```
Shallow(expr, depth)
```

> shows `depth - 1` levels.

```
Shallow(expr, {depth, length})
```

> shows `depth - 1` levels and at most `length` arguments.

`Shallow` has no evaluation of its own.

### Examples

```
>> Shallow(Nest(f, x, 10))
f(f(f(<<1>>)))

>> Shallow(Range(25))
{1,2,3,4,5,6,7,8,9,10,<<15>>}
```

### Related terms 
`Short`, `Skeleton`
