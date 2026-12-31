## NotDoubleVerticalBar

```
NotDoubleVerticalBar(x, y, ...)

x ∦ y
```

> is the infix operator `∦`, also written `\[NotDoubleVerticalBar]`. It has no built-in meaning, so it stays unevaluated.

`x ∦ y ∦ z` is the single call `NotDoubleVerticalBar(x, y, z)`.

### Examples

```
>> FullForm(a ∦ b ∦ c)
NotDoubleVerticalBar(a, b, c)

>> NotDoubleVerticalBar(a, b)
a∦b
```
