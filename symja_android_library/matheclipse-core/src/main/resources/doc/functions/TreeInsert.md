## TreeInsert

```
TreeInsert(tree, child, pos)
```

> inserts `child` at the position `pos`. The last index of `pos` is the place among the siblings; `-1` is after the last one.

### Examples

```
>> TreeInsert(Tree(r, {u, v}), n, 2)
Tree(r,{Tree(u,None),Tree(n,None),Tree(v,None)})

>> TreeInsert(Tree(r, {u, v}), n, -1)
Tree(r,{Tree(u,None),Tree(v,None),Tree(n,None)})
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeInsert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L828)
