## NotSquareSubsetEqual

```
NotSquareSubsetEqual(x, y, ...)

x ⋢ y
```

> is the infix operator `⋢`, also written `\[NotSquareSubsetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋢ y ⋢ z` is the single call `NotSquareSubsetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋢ b ⋢ c)
NotSquareSubsetEqual(a, b, c)

>> NotSquareSubsetEqual(a, b)
a⋢b
```
