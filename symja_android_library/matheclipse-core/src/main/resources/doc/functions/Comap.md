## Comap

```
Comap({f1, f2, ...}, x)
```

> gives `{f1(x), f2(x), ...}`. Other heads than `List` and associations keep their structure.

```
Comap(fs, x, levelspec)
```

> applies the parts of `fs` at the levels in `levelspec` to `x`, the deepest parts first: `Comap({f, {g, h}}, x, 2)` gives `{f(x), {g(x), h(x)}[x]}`.

```
Comap(fs)[x]
```

> is the operator form of `Comap`.

### Examples

```
>> Comap({Min, Max, Length}, {7, 2, 9})
{2,9,3}

>> Comap(<|"lo" -> Min, "hi" -> Max|>, {4, 8, 1})
<|lo->1,hi->8|>
```

### Related terms 
[Map](Map.md), [Through](Through.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Comap](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ListOperatorFunctions.java#L72)
