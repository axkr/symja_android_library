## SucceedsSlantEqual

```
SucceedsSlantEqual(x, y, ...)

x ≽ y
```

> is the infix operator `≽`, also written `\[SucceedsSlantEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≽ y ≽ z` is the single call `SucceedsSlantEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≽ b ≽ c)
SucceedsSlantEqual(a, b, c)

>> SucceedsSlantEqual(a, b)
a≽b
```
