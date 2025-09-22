package com.jooyeon.market.ingester;

import java.util.*;

public final class DbFixedPlanner {
    private final int slotsPerSession;   // ex) 50 (env: DB_SLOTS_PER_SESSION)
    private final int sessionCount;      // ex) ????* 2 (?±ë‹¹ 2 ?¸ì…˜)
    private final List<List<String>> fixedPlan;
    
    public DbFixedPlanner(int slotsPerSession, int sessionCount, List<String> symbols) {
        this.slotsPerSession = Math.max(0, slotsPerSession);
        this.sessionCount    = Math.max(0, sessionCount);
        this.fixedPlan       = buildFixed(symbols);
    }

    private List<List<String>> buildFixed(List<String> symbols) {
        List<List<String>> out = new ArrayList<>(sessionCount);
        for (int i = 0; i < sessionCount; i++) out.add(new ArrayList<>(slotsPerSession));

        int cursor = 0;
        for (int s = 0; s < sessionCount; s++) {
        for (int k = 0; k < slotsPerSession && cursor < symbols.size(); k++) {
            out.get(s).add(symbols.get(cursor++));
        }
        // ë³´ê¸° ì¢‹ì? ?•ë ¬(? íƒ)
        Collections.sort(out.get(s));
        }

        // ì´ˆê³¼ë¶??ˆë‚´
        int capacity = sessionCount * slotsPerSession;
        if (symbols.size() > capacity) {
        System.out.printf("[DbFixedPlanner] %d symbols not assigned (capacity=%d).%n",
            (symbols.size() - capacity), capacity);
        }

        return Collections.unmodifiableList(out);
    }

    public List<List<String>> plan() { return fixedPlan; }
}
