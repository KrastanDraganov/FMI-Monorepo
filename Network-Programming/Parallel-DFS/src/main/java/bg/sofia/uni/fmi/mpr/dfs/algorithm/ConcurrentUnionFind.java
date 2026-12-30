package bg.sofia.uni.fmi.mpr.dfs.algorithm;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

/**
 * Lock-free disjoint-set forest. Roots are always linked from the larger index to the smaller
 * one, so concurrent unions can never create a cycle; {@link #find} uses path halving, where
 * each CAS only replaces a parent link with one of its own ancestors.
 *
 * <p>Only elements registered with {@link #makeSet} may be passed to {@link #find} / {@link #union}.
 */
final class ConcurrentUnionFind {

    private static final VarHandle PARENT = MethodHandles.arrayElementVarHandle(int[].class);

    private final int[] parent;

    ConcurrentUnionFind(int size) {
        this.parent = new int[size];
    }

    void makeSet(int element) {
        PARENT.setRelease(parent, element, element);
    }

    int find(int element) {
        int current = element;

        while (true) {
            int up = (int) PARENT.getAcquire(parent, current);

            if (up == current) {
                return current;
            }

            int grandParent = (int) PARENT.getAcquire(parent, up);

            if (grandParent != up) {
                PARENT.compareAndSet(parent, current, up, grandParent);
            }

            current = grandParent;
        }
    }

    void union(int first, int second) {
        while (true) {
            int a = find(first);
            int b = find(second);

            if (a == b) {
                return;
            }

            int child = Math.max(a, b);
            int root = Math.min(a, b);

            if (PARENT.compareAndSet(parent, child, child, root)) {
                return;
            }
        }
    }
}
