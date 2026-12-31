## TreeLevel

```
TreeLevel(tree, levelspec)
```

> gives the subtrees of `tree` on the given levels.

The subtrees are visited in post-order: the children from left to right before their parent.

A level specification `n` means the levels `1` to `n`, `{n}` the level `n` only, and `{n1, n2}` the levels `n1` to `n2`. The root is on level `0`; a negative level counts from the bottom, the leaves are on level `-1`.

### Examples

```
>> TreeLevel(Tree(r, {u, Tree(v, {w})}), {1})
{Tree(u,None),Tree(v,{Tree(w,None)})}

>> TreeLevel(Tree(r, {u, Tree(v, {w})}), {-1})
{Tree(u,None),Tree(w,None)}
```

### Related terms 
[Tree](Tree.md), [TreeQ](TreeQ.md), [TreeData](TreeData.md), [TreeChildren](TreeChildren.md), [TreeMap](TreeMap.md), [ExpressionTree](ExpressionTree.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TreeLevel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TreeFunctions.java#L456)
