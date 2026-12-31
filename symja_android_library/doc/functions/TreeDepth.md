## TreeDepth

```
TreeDepth(tree)
```

> gives the number of edges on the longest path from the root to a leaf.

### Examples

```
>> TreeDepth(Tree(r, {u, Tree(v, {w, z})}))
2

>> TreeDepth(Tree(u, None))
0
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeDepth](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L306)
