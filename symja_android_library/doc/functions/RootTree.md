## RootTree

```
RootTree(tree)
```

> gives the root of `tree` with an empty list of children.

```
RootTree(tree, n)
```

> gives `tree` down to the level `n`.

### Examples

```
>> RootTree(Tree(r, {u, Tree(v, {w})}))
Tree(r,{})

>> RootTree(Tree(r, {u, Tree(v, {w})}), 1)
Tree(r,{Tree(u,None),Tree(v,{})})
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RootTree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L416)
