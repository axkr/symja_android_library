## SubsetEqual

```
SubsetEqual(x, y, ...)

x ⊆ y
```

> is the infix operator `⊆`, also written `\[SubsetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⊆ y ⊆ z` is the single call `SubsetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⊆ b ⊆ c)
SubsetEqual(a, b, c)

>> SubsetEqual(a, b)
a⊆b
```
