## ReverseEquilibrium

```
ReverseEquilibrium(x, y, ...)

x ⇋ y
```

> is the infix operator `⇋`, also written `\[ReverseEquilibrium]`. It has no built-in meaning, so it stays unevaluated.

`x ⇋ y ⇋ z` is the single call `ReverseEquilibrium(x, y, z)`.

### Examples

```
>> FullForm(a ⇋ b ⇋ c)
ReverseEquilibrium(a, b, c)

>> ReverseEquilibrium(a, b)
a⇋b
```
