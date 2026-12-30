## RowLines

```
RowLines -> True
```

> is an older option of `Grid`: lines between the rows. `Dividers` takes precedence.

`RowLines` has no evaluation of its own.

### Examples

```
>> Grid({{1, 2}, {3, 4}}, RowLines -> True) // TeXForm
\begin{array}{cc}
 1 & 2 \\
\hline
 3 & 4 \\
\end{array}
```

### Related terms 
`Grid`, `Dividers`, [RowSpacings](RowSpacings.md)
