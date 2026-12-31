## Tabular

```
Tabular({{v11, v12, ...}, {v21, v22, ...}, ...}, {key1, key2, ...})
Tabular({{v11, v12, ...}, {v21, v22, ...}, ...})
Tabular({assoc1, assoc2, ...})
Tabular(<|key1 -> {v11, v21, ...}, key2 -> {v12, v22, ...}, ...|>)
```

> is a table of named columns. The rows may be given as lists together with the column keys, or as associations; a key missing in a row is `Missing("NotAvailable")` there. Rows given as lists must have the same length, otherwise the result is a `Failure("TabularRowList", ...)` with the message `Tabular::rlist`. The columns after the last key get the keys `"Column3"`, `"Column4"`, ..., and keys after the last column are left out. Rows given as lists without keys make a table without column keys. The last form, an association of columns of equal length, is the normal form; a table without column keys has the keys `1, 2, ...` there.

`Part`, `Length` and `Dimensions` count rows first and columns second, and a column may be given by its key: `table[[i]]` is the `TabularRow` `i`, `table[[All, key]]` the `TabularColumn` `key`, `table[[i, key]]` a value, and a list or a `Span` of rows or columns gives a table again. `table[rows, columns]` is the same as `table[[rows, columns]]`. `Normal(table)` gives the rows as associations, or as lists in a table without column keys. A column key which is not in the table gives the message `Part::pcmiss`.

### Examples

```
>> tb = Tabular({{4, "p"}, {5, "q"}, {6, "r"}}, {"n", "s"})
Tabular(<|n->{4,5,6},s->{p,q,r}|>)

>> {Dimensions(tb), ColumnKeys(tb)}
{{3,2},{n,s}}

>> {tb[[2]], tb[All, "n"], tb[[-1, "s"]]}
{TabularRow(<|n->5,s->q|>),TabularColumn({4,5,6}),r}

>> tb[[2 ;; 3]]
Tabular(<|n->{5,6},s->{q,r}|>)

>> Normal(tb)
{<|n->4,s->p|>,<|n->5,s->q|>,<|n->6,s->r|>}

>> Tabular({{4, 5}}, {"n"})
Tabular(<|n->{4},Column2->{5}|>)

>> tk = Tabular({{4, "p"}, {5, "q"}}); {ColumnKeys(tk), Normal(tk)}
{None,{{4,p},{5,q}}}
```

### Related terms 
[ToTabular](ToTabular.md), [ColumnKeys](ColumnKeys.md), [TabularColumn](TabularColumn.md), [TabularRow](TabularRow.md), [Dataset](Dataset.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Tabular](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TabularFunctions.java#L497)
