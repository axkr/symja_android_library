## TreeExpression

```
TreeExpression(tree)
```

> gives the expression `tree` stands for: the data of a leaf, or the data of an inner node applied to the expressions of its children. It is the inverse of `ExpressionTree`.

### Examples

```
>> TreeExpression(ExpressionTree(f(x, g(y, 2))))
f(x,g(y,2))

>> TreeExpression(Tree(Plus, {1, 2, Tree(Times, {3, 4})}))
15
```

### Related terms 
[ExpressionTree](ExpressionTree.md), [Tree](Tree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeExpression](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L306)
