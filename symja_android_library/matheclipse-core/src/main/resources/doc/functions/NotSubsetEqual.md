## NotSubsetEqual

```
NotSubsetEqual(x, y, ...)

x ⊈ y
```

> is the infix operator `⊈`, also written `\[NotSubsetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊈ y ⊈ z` is the single call `NotSubsetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊈ b ⊈ c)
NotSubsetEqual(a, b, c)

>> NotSubsetEqual(a, b)
a⊈b
```
