## TreeDelete

```
TreeDelete(tree, pos)
```

> removes the subtree at the position `pos`. The parent keeps its list of children, which may become empty.

### Examples

```
>> TreeDelete(Tree(r, {u, v, w}), 2)
Tree(r,{Tree(u,None),Tree(w,None)})

>> TreeDelete(Tree(r, {u, Tree(v, {w})}), {2, 1})
Tree(r,{Tree(u,None),Tree(v,{})})
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeDelete](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L879)
