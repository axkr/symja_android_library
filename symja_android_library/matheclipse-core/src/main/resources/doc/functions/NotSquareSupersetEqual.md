## NotSquareSupersetEqual

```
NotSquareSupersetEqual(x, y, ...)

x ⋣ y
```

> is the infix operator `⋣`, also written `\[NotSquareSupersetEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋣ y ⋣ z` is the single call `NotSquareSupersetEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋣ b ⋣ c)
NotSquareSupersetEqual(a, b, c)

>> NotSquareSupersetEqual(a, b)
a⋣b
```
