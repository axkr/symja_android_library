## NotReverseElement

```
NotReverseElement(x, y, ...)

x ∌ y
```

> is the infix operator `∌`, also written `\[NotReverseElement]`. It has no built-in meaning, so it stays unevaluated.

`x ∌ y ∌ z` is the single call `NotReverseElement(x, y, z)`.

### Examples

```
>> FullForm(a ∌ b ∌ c)
NotReverseElement(a, b, c)

>> NotReverseElement(a, b)
a∌b
```
