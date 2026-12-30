## NotPrecedes

```
NotPrecedes(x, y, ...)

x ⊀ y
```

> is the infix operator `⊀`, also written `\[NotPrecedes]`. It has no built-in meaning, so it stays unevaluated.

`x ⊀ y ⊀ z` is the single call `NotPrecedes(x, y, z)`.

### Examples

```
>> FullForm(a ⊀ b ⊀ c)
NotPrecedes(a, b, c)

>> NotPrecedes(a, b)
a⊀b
```
