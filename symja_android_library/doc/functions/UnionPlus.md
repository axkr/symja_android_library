## UnionPlus

```
UnionPlus(x, y, ...)

x ⊎ y
```

> is the infix operator `⊎`, also written `\[UnionPlus]`. It has no built-in meaning, so it stays unevaluated.

`x ⊎ y ⊎ z` is the single call `UnionPlus(x, y, z)`.

### Examples

```
>> FullForm(a ⊎ b ⊎ c)
UnionPlus(a, b, c)

>> UnionPlus(a, b)
a⊎b
```
