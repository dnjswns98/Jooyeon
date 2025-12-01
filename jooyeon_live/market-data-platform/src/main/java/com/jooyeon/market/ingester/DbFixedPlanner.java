package com.jooyeon.market.ingester;

import java.util.*;

public final class DbFixedPlanner {
    private final int slotsPerSession;   // ex) 50 (env: DB_SLOTS_PER_SESSION)
    private final int sessionCount;      // ex) slotsPerSession * 2 (세션당 2 슬롯)
    private final List<List<String>> fixedPlan;
    
    public DbFixedPlanner(int slotsPerSession, int sessionCount, List<String> symbols) {
        this.slotsPerSession = Math.max(0, slotsPerSession);
        this.sessionCount    = Math.max(0, sessionCount);
        this.fixedPlan       = buildFixed(symbols);
    }

    private List<List<String>> buildFixed(List<String> symbols) {
        System.out.println("[DbFixedPlanner] 심볼 분배 시작: 총 " + symbols.size() + "개 종목, " + sessionCount + "개 세션, 세션당 " + slotsPerSession + "개 슬롯");
        
        List<List<String>> out = new ArrayList<>(sessionCount);
        for (int i = 0; i < sessionCount; i++) out.add(new ArrayList<>(slotsPerSession));

        int cursor = 0;
        for (int s = 0; s < sessionCount; s++) {
        for (int k = 0; k < slotsPerSession && cursor < symbols.size(); k++) {
            out.get(s).add(symbols.get(cursor++));
        }
        // 보기 좋게 정렬(선택)
        Collections.sort(out.get(s));
        System.out.println("[DbFixedPlanner] session#" + s + " 할당: " + out.get(s).size() + "개 종목 - " + out.get(s));
        }

        // 초과 알림
        int capacity = sessionCount * slotsPerSession;
        if (symbols.size() > capacity) {
            System.out.printf("[DbFixedPlanner] ⚠️ %d symbols not assigned (capacity=%d).%n",
                (symbols.size() - capacity), capacity);
        } else {
            System.out.println("[DbFixedPlanner] ✅ 모든 종목 할당 완료: " + cursor + "개 종목이 " + sessionCount + "개 세션에 분배됨");
        }

        return Collections.unmodifiableList(out);
    }

    public List<List<String>> plan() { return fixedPlan; }
}
