package com.pixel.pixelbank.core;
/** Bounded exact-change search; counts ordered 50,20,10,5,1. */
public final class CashPlan {
    private static final int[] VALUES = {50,20,10,5,1};
    public static int[] exact(int amount, int[] counts) {
        if (amount <= 0 || amount > 1000 || counts.length != 5) return null;
        int[][] plans = new int[amount+1][]; plans[0] = new int[5];
        for (int i=0;i<5;i++) for (int n=0;n<Math.min(counts[i],amount/VALUES[i]);n++)
            for (int v=amount;v>=VALUES[i];v--) if (plans[v]==null && plans[v-VALUES[i]]!=null) {
                plans[v]=plans[v-VALUES[i]].clone(); plans[v][i]++;
            }
        return plans[amount];
    }
}
