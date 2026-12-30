## NotPrecedesSlantEqual

```
NotPrecedesSlantEqual(x, y, ...)

x ⋠ y
```

> is the infix operator `⋠`, also written `\[NotPrecedesSlantEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋠ y ⋠ z` is the single call `NotPrecedesSlantEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋠ b ⋠ c)
NotPrecedesSlantEqual(a, b, c)

>> NotPrecedesSlantEqual(a, b)
a⋠b
```
