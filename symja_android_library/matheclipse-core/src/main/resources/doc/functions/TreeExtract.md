## TreeExtract

```
TreeExtract(tree, pos)
```

> gives the subtree at the position `pos`.

```
TreeExtract(tree, {pos1, pos2, ...})
```

> gives the list of the subtrees at the positions.

### Examples

```
>> TreeExtract(Tree(r, {u, Tree(v, {w})}), {2, 1})
Tree(w,None)
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeExtract](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L722)
