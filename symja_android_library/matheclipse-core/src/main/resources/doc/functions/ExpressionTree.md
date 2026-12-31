## ExpressionTree

```
ExpressionTree(expr)
```

> gives the tree of `expr`: an atom is a leaf, a compound expression a node with its head as data and its arguments as children.

```
ExpressionTree(expr, structure)
```

> chooses the data of the inner nodes: `"Heads"` (the default), `"HeadTrees"` (a compound head becomes a tree), `"Subexpressions"` (the whole subexpression) or `"Atoms"` (`Null`).

### Examples

```
>> ExpressionTree(a + b*c)
Tree(Plus,{Tree(a,None),Tree(Times,{Tree(b,None),Tree(c,None)})})

>> ExpressionTree(f(x, g(y)), "Subexpressions")
Tree(f(x,g(y)),{Tree(x,None),Tree(g(y),{Tree(y,None)})})
```

### Related terms 
[TreeExpression](TreeExpression.md), [Tree](Tree.md), [TreeForm](TreeForm.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ExpressionTree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L926)
