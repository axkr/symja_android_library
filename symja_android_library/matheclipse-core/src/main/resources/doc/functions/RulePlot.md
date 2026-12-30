## RulePlot

```
RulePlot(CellularAutomaton(rule))
```

> draws the rule of a one dimensional cellular automaton: an icon for every neighbourhood with its cells, and below them the new value of the centre cell.

```
RulePlot(SubstitutionSystem(rules))
```

> draws an icon for each rule `lhs -> rhs` of a substitution system: the cells of `lhs` above the cells of `rhs`, left aligned.

The rule of the automaton is a number (two colours, range 1), `{n, k}` for `k` colours, `{n, k, r}` for range `r`, or a totalistic rule `{n, {k, 1}}` or `{n, {k, 1}, r}`, whose icons show the sum of the neighbourhood as the gray of one bar above the new value. The icons run from the highest neighbourhood down. Value 0 is white, the highest value black, values in between gray.

The rules of a substitution system may replace strings, whose characters take grays in alphabetical order (the first white, the last black), or cell values (a value or a list of them). The icons stand in the cells of a light gray grid, more than 16 of them in rows of 9. Other arguments stay unevaluated.

### Examples

```
>> RulePlot(CellularAutomaton(30))

>> RulePlot(CellularAutomaton({1599, {3, 1}}))

>> RulePlot(SubstitutionSystem({"A" -> "AB", "B" -> "A"}))

>> RulePlot(SubstitutionSystem({0 -> {0, 1, 0}, 1 -> {1, 1, 1}}))
```

### Related terms
[CellularAutomaton](CellularAutomaton.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RulePlot](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L796)
