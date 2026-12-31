## TildeFullEqual

```
TildeFullEqual(x, y, ...)

x ≅ y
```

> is the infix operator `≅`, also written `\[TildeFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≅ y ≅ z` is the single call `TildeFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≅ b ≅ c)
TildeFullEqual(a, b, c)

>> TildeFullEqual(a, b)
a≅b
```
