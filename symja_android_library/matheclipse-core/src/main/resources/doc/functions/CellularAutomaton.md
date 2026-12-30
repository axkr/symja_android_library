## CellularAutomaton

```
CellularAutomaton(rule-or-pure-function, initial-conndition, steps)
```

> create a list of the evolution `steps` of the cellular automaton from the `rule-or-pure-function` specification for the `initial-condition`.

```
CellularAutomaton(rule-or-pure-function, initial-conndition, {steps, offsets})
```

> only the cells at the `offsets`: `x` for the cells `0` to `x`, `{x}` for a list with the cell `x`, `{{x}}` for the cell `x` itself, `{x1, x2}` or `{x1, x2, dx}` for a range and `All` for the whole region. A two-dimensional automaton has an offset specification for each dimension.

See:  
* [Wikipedia - Cellular automaton](https://en.wikipedia.org/wiki/Cellular_automaton)


### Examples

```
>> CellularAutomaton(Xor(#, #5) &, {{1}, 0}, 3)
{{0,0,0,0,0,0,1,0,0,0,0,0,0},{0,0,0,0,1,0,0,0,1,0,0,0,0},{0,0,1,0,0,0,0,0,0,0,1,0,0},{1,0,0,0,1,0,0,0,1,0,0,0,1}}

>> CellularAutomaton(30, {{1},0}, {8,{{0}}})
{1,1,0,1,1,1,0,0,1}

>> CellularAutomaton({1008, 2, 1, 2}, {{{1}, {1}}, 0},5) 
{{0,0,0,1},{0,0,1,0},{0,0,0,0},{0,1,0,0},{0,0,1,0},{1,0,0,1}}
``` 

The number of black cells in each step of rule 30, started with one black cell: [OEIS - A070952](https://oeis.org/A070952)

```
>> Map(Total, CellularAutomaton(30, {{1}, 0}, 11))
{1,3,3,6,4,9,5,12,7,12,11,14}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CellularAutomaton](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/CellularAutomaton.java#L23)
