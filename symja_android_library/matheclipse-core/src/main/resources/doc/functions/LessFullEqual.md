## LessFullEqual

```
LessFullEqual(x, y, ...)

x ≦ y
```

> is the infix operator `≦`, also written `\[LessFullEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≦ y ≦ z` is the single call `LessFullEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≦ b ≦ c)
LessFullEqual(a, b, c)

>> LessFullEqual(a, b)
a≦b
```
