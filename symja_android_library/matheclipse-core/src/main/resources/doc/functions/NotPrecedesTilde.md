## NotPrecedesTilde

```
NotPrecedesTilde(x, y, ...)

x ⋨ y
```

> is the infix operator `⋨`, also written `\[NotPrecedesTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ⋨ y ⋨ z` is the single call `NotPrecedesTilde(x, y, z)`.

### Examples

```
>> FullForm(a ⋨ b ⋨ c)
NotPrecedesTilde(a, b, c)

>> NotPrecedesTilde(a, b)
a⋨b
```
