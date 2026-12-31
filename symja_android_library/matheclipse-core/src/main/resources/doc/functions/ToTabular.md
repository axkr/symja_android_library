## ToTabular

```
ToTabular({assoc1, assoc2, ...})
ToTabular(<|key1 -> column1, ...|>)
ToTabular(dataset)
ToTabular({row1, row2, ...}, "Rows", "ColumnKeys" -> {key1, key2, ...})
ToTabular({column1, column2, ...}, "Columns", "ColumnKeys" -> {key1, key2, ...})
ToTabular(<|key1 -> column1, ...|>, "Columns")
```

> converts rows given as associations, an association of columns, a `Dataset`, or lists of rows or columns into a `Tabular`. Without `"ColumnKeys"` lists of rows or columns make a table without column keys. A column shorter than the longest one is filled up with `Missing("NotAvailable")`.

### Examples

```
>> ToTabular({<|"n" -> 4, "s" -> "p"|>, <|"n" -> 5, "s" -> "q"|>})
Tabular(<|n->{4,5},s->{p,q}|>)

>> ToTabular({{4, 5}, {"p", "q"}}, "Columns", "ColumnKeys" -> {"n", "s"})
Tabular(<|n->{4,5},s->{p,q}|>)

>> ToTabular(<|"n" -> {4, 5}, "s" -> {"p"}|>, "Columns")
Tabular(<|n->{4,5},s->{p,Missing(NotAvailable)}|>)
```

### Related terms 
[Tabular](Tabular.md), [Dataset](Dataset.md), [ColumnKeys](ColumnKeys.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ToTabular](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TabularFunctions.java#L530)
