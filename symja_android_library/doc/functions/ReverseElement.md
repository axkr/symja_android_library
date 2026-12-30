## ReverseElement

```
ReverseElement(x, y, ...)

x ∋ y
```

> is the infix operator `∋`, also written `\[ReverseElement]`. It has no built-in meaning, so it stays unevaluated.

`x ∋ y ∋ z` is the single call `ReverseElement(x, y, z)`.

### Examples

```
>> FullForm(a ∋ b ∋ c)
ReverseElement(a, b, c)

>> ReverseElement(a, b)
a∋b
```
