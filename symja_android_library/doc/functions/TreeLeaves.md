## TreeLeaves

```
TreeLeaves(tree)
```

> gives the leaves of `tree` from left to right.

### Examples

```
>> TreeLeaves(Tree(r, {u, Tree(v, {w})}))
{Tree(u,None),Tree(w,None)}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeLeaves](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L306)
