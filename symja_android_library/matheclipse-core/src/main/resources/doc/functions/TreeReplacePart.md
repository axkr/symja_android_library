## TreeReplacePart

```
TreeReplacePart(tree, pos -> new)
```

> replaces the subtree at `pos` by `new`; a `new` which is not a tree becomes a leaf.

```
TreeReplacePart(tree, {pos1 -> new1, ...})
```

> replaces several subtrees.

```
TreeReplacePart(rules)
```

> is the operator form.

Positions which are not in the tree and the root position `{}` are ignored.

### Examples

```
>> TreeReplacePart(Tree(r, {u, Tree(v, {w})}), {2, 1} -> n)
Tree(r,{Tree(u,None),Tree(v,{Tree(n,None)})})
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeLevel](TreeLevel.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeReplacePart](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L789)
