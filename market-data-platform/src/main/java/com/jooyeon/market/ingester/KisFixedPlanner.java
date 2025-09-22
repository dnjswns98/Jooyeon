package com.jooyeon.market.ingester;

import java.util.*;

public final class KisFixedPlanner {
  private final int slotsPerSession;
  private final int sessionCount;
  private final boolean withQuotes;
  private final List<List<String>> fixedPlan;

  public KisFixedPlanner(int slotsPerSession, int sessionCount, boolean withQuotes, List<String> symbols) {
    this.slotsPerSession = slotsPerSession;
    this.sessionCount    = sessionCount;
    this.withQuotes      = withQuotes;
    this.fixedPlan       = buildFixed(symbols);
  }

  private List<List<String>> buildFixed(List<String> symbols) {
    int costPerSymbol = withQuotes ? 2 : 1;
    int capPerSession = Math.max(0, slotsPerSession / costPerSymbol); // 41/2=20
    List<List<String>> out = new ArrayList<>();
    for (int i = 0; i < sessionCount; i++) out.add(new ArrayList<>());

    int cursor = 0;
    for (int s = 0; s < sessionCount; s++) {
      for (int k = 0; k < capPerSession && cursor < symbols.size(); k++) {
        out.get(s).add(symbols.get(cursor++));
      }
    }

    // Drop excess symbols - fixed plan is the goal
    if (cursor < symbols.size()) {
      System.out.printf("[FixedPlanner] %d symbols not assigned (capacity=%d).%n",
        (symbols.size() - cursor), sessionCount * capPerSession);
    }

    // Sort for logs
    out.forEach(Collections::sort);
    return out;
  }

  public List<List<String>> plan() { return fixedPlan; }
}
