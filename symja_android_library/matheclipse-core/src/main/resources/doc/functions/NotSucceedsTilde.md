## NotSucceedsTilde

```
NotSucceedsTilde(x, y, ...)

x ⋩ y
```

> is the infix operator `⋩`, also written `\[NotSucceedsTilde]`. It has no built-in meaning, so it stays unevaluated.

`x ⋩ y ⋩ z` is the single call `NotSucceedsTilde(x, y, z)`.

### Examples

```
>> FullForm(a ⋩ b ⋩ c)
NotSucceedsTilde(a, b, c)

>> NotSucceedsTilde(a, b)
a⋩b
```
